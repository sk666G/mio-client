/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.misc;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.PacketEvent;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.LocalPlayerTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import dev.schizo.client.managers.ConfigurationManager;
import dev.schizo.client.utils.world.WorldUtils;
import dev.schizo.client.utils.FileUtils;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.DeferredModuleActionGuard;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.options.DimensionType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;

public class CoordLoggerModule extends Module {
   static final long MAX_COORDINATE_LOG_BYTES = 8L * 1024L * 1024L;
   private static final DateTimeFormatter timestampFormatter;
   private final Setting<Boolean> disconnectSetting;
   private final Setting<Boolean> deathSetting;
   private final Setting<Boolean> fileSetting;
   // A single immutable snapshot prevents network-thread readers from observing
   // coordinates assembled from different client ticks.
   private volatile CoordinateSnapshot cachedCoordinates;
   private final AtomicLong lifecycleGeneration = new AtomicLong();
   private final Object fileWriteLock = new Object();

   record CoordinateSnapshot(
      int x,
      int y,
      int z,
      DimensionType dimension,
      Object level,
      Object player
   ) {
   }

   void cacheCoordinates(int x, int y, int z, DimensionType dimension) {
      this.cacheCoordinates(x, y, z, dimension, null, null);
   }

   void cacheCoordinates(int x, int y, int z, DimensionType dimension, Object level, Object player) {
      this.cachedCoordinates = dimension == null
         ? null
         : new CoordinateSnapshot(x, y, z, dimension, level, player);
   }

   CoordinateSnapshot snapshotCoordinates() {
      return this.cachedCoordinates;
   }

   void clearCachedCoordinates() {
      this.cachedCoordinates = null;
   }

   long lifecycleGeneration() {
      return this.lifecycleGeneration.get();
   }

   boolean isCurrentDeferredSave(
      CoordinateSnapshot snapshot,
      long expectedGeneration,
      Object currentLevel,
      Object currentPlayer,
      boolean allowDisconnect
   ) {
      if (snapshot == null || !this.isToggled()) {
         return false;
      }
      long currentGeneration = this.lifecycleGeneration.get();
      if (expectedGeneration != currentGeneration) {
         return false;
      }
      if (DeferredModuleActionGuard.isCurrent(
         true,
         expectedGeneration,
         currentGeneration,
         snapshot.level(),
         currentLevel,
         snapshot.player(),
         currentPlayer
      )) {
         return true;
      }
      // A disconnect snapshot remains valid after Minecraft clears its world,
      // but never after a different world has already been installed.
      return allowDisconnect
         && currentLevel == null
         && (currentPlayer == null || currentPlayer == snapshot.player());
   }

   private void appendRetainedEntry(String entry) {
      Path directory = ConfigurationManager.ROOT_DIRECTORY;
      this.appendRetainedEntry(directory.resolve("coordlogger.txt"), entry);
   }

   void appendRetainedEntry(Path logFile, String entry) {
      synchronized (this.fileWriteLock) {
         try {
            Stream<String> existingLines;
            if (Files.exists(logFile, LinkOption.NOFOLLOW_LINKS)) {
               if (Files.isSymbolicLink(logFile)
                  || !Files.isRegularFile(logFile, LinkOption.NOFOLLOW_LINKS)) {
                  ClientAccess.logger.warn("Skipping coordinate log write because coordlogger.txt is not a regular file");
                  return;
               }
               if (Files.size(logFile) > MAX_COORDINATE_LOG_BYTES) {
                  ClientAccess.logger.warn(
                     "Skipping coordinate log write because coordlogger.txt exceeds {} bytes",
                     MAX_COORDINATE_LOG_BYTES
                  );
                  return;
               }
               existingLines = Files.lines(logFile);
            } else {
               existingLines = Stream.empty();
            }

            List<String> retainedLines;
            try (existingLines) {
               retainedLines = Stream.concat(existingLines, Stream.of(entry))
                  .filter(this::isRetainedEntry)
                  .toList();
            }
            String retainedText = String.join(System.lineSeparator(), retainedLines);
            if (!retainedText.isEmpty()) {
               retainedText += System.lineSeparator();
            }
            FileUtils.writeUtf8Atomically(logFile, retainedText);
         } catch (IOException | UncheckedIOException writeFailure) {
            ClientAccess.logger.warn("Could not update coordinate log", writeFailure);
         }
      }
   }

   private boolean isRetainedEntry(String entry) {
      if (entry == null || entry.isBlank()) {
         return false;
      }
      String[] fields = entry.split(("\\|"));
      int fieldCount = fields.length;

      if (fieldCount != (3)) {
         // Preserve nonblank legacy or manually edited lines rather than silently destroying them.
         return true;
      }

      try {
         LocalDateTime now = LocalDateTime.now();

         String timestampText = fields[2];
         String timestampSnapshot = timestampText.trim();
         DateTimeFormatter parserFormatter = timestampFormatter;
         LocalDateTime entryTime = LocalDateTime.parse(timestampSnapshot, parserFormatter);
         ChronoUnit ageUnit = ChronoUnit.DAYS;
         long ageDays = ageUnit.between(entryTime, now);

         return ageDays < 7L;
      } catch (DateTimeParseException invalidTimestamp) {
         return true;
      }
   }

   private void saveCoordinates(String reason, boolean allowDisconnect, long expectedGeneration) {
      if (this.lifecycleGeneration.get() != expectedGeneration) {
         return;
      }
      CoordinateSnapshot snapshot = this.snapshotCoordinates();
      if (snapshot == null || this.lifecycleGeneration.get() != expectedGeneration) {
         return;
      }

      Minecraft minecraft = ClientAccess.schizoMinecraft;
      Runnable save = () -> {
         if (this.isCurrentDeferredSave(
            snapshot,
            expectedGeneration,
            minecraft.level,
            minecraft.player,
            allowDisconnect
         )) {
            this.saveCoordinates(snapshot, reason);
         }
      };

      if (minecraft.isSameThread()) {
         save.run();
         return;
      }
      try {
         minecraft.executeIfPossible(save);
      } catch (RuntimeException dispatchFailure) {
         ClientAccess.logger.warn("Could not dispatch coordinate save to the client thread", dispatchFailure);
      }
   }

   private void saveCoordinates(CoordinateSnapshot snapshot, String reason) {
      String coordinates = "X: %d, Y: %d, Z: %d in The %s".formatted(
         snapshot.x(), snapshot.y(), snapshot.z(), snapshot.dimension().getDisplayName()
      );
      StringBuilder entry = new StringBuilder().append(coordinates).append(" | ").append(reason);
      KeyboardHandler keyboard = ClientAccess.schizoMinecraft.keyboardHandler;
      if (!dev.schizo.client.utils.CoordinatePrivacy.isEnabled()) keyboard.setClipboard(entry.toString());

      if (this.fileSetting.getValue()) {
         String timestamp = LocalDateTime.now().format(timestampFormatter);
         String retainedEntry = entry.append(" | ").append(timestamp).toString();
         try {
            ClientAccess.executorService.submit(() -> this.appendRetainedEntry(retainedEntry));
         } catch (java.util.concurrent.RejectedExecutionException rejected) {
            ClientAccess.logger.warn("Could not schedule coordinate log write", rejected);
         }
      }
   }

   static {

      timestampFormatter = DateTimeFormatter.ofPattern(("HH:mm dd-MM-yyyy"));
   }

   @EventHandler
   private void onDisconnect(MinecraftDisconnectEvent event) {
      long expectedGeneration = this.lifecycleGeneration.get();
      try {
         if (this.disconnectSetting.getValue()) {
            this.saveCoordinates("Disconnect", true, expectedGeneration);
         }
      } finally {
         this.clearCachedCoordinates();
      }
   }

   @EventHandler
   private void onPlayerTick(LocalPlayerTickEvent event) {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      if (player == null) {
         this.clearCachedCoordinates();
         return;
      }
      Minecraft minecraft = ClientAccess.schizoMinecraft;
      this.cacheCoordinates(
         player.getBlockX(),
         player.getBlockY(),
         player.getBlockZ(),
         WorldUtils.getDimension(),
         minecraft.level,
         player
      );
   }

   @EventHandler
   private void onPacketReceive(
      PacketEvent.Receive event
   ) {
      long expectedGeneration = this.lifecycleGeneration.get();
      if (event.getPacket() instanceof ClientboundPlayerCombatKillPacket) {
         try {
            ClientAccess.schizoMinecraft.executeIfPossible(() -> {
               if (!this.isToggled()
                  || this.lifecycleGeneration.get() != expectedGeneration
                  || !this.deathSetting.getValue()) {
                  return;
               }
               this.saveCoordinates("Death", false, expectedGeneration);
            });
         } catch (RuntimeException dispatchFailure) {
            ClientAccess.logger.warn("Could not dispatch coordinate death save to the client thread", dispatchFailure);
         }
      }
   }

   @Override
   public void onEnable() {
      this.lifecycleGeneration.incrementAndGet();
      this.clearCachedCoordinates();
   }

   @Override
   public void onDisable() {
      this.lifecycleGeneration.incrementAndGet();
      this.clearCachedCoordinates();
   }

   public CoordLoggerModule() {
      super("CoordLogger", "Saves your coordinates whenever you log/die.", ModuleCategory.MISC, new String[0]);
      this.disconnectSetting = this.add(new BooleanSetting("Log", true));
      this.deathSetting = this.add(new BooleanSetting("Death", true));
      this.fileSetting = this.add(new BooleanSetting("File", false));
   }

}
