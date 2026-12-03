/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.managers;

import dev.schizo.client.config.LegacySocialMigration;
import dev.schizo.client.config.LegacyDirectoryMigration;
import dev.schizo.client.config.ConfigFileReader;
import dev.schizo.client.config.BackedUpConfigWriter;
import dev.schizo.client.config.SafeModeManager;
import dev.schizo.client.config.SafeModePersistencePolicy;
import dev.schizo.client.config.ConfigurationBackupManager;
import dev.schizo.client.config.ModulePresetCodec;
import dev.schizo.client.config.JsonStateTransaction;
import dev.schizo.client.config.ConfigurationSaveGate;
import dev.schizo.client.config.ConfigPathGuard;
import dev.schizo.client.config.PresetUndoState;
import dev.schizo.client.render.BundledResourceInstaller;
import dev.schizo.client.utils.FileUtils;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.commands.PanicCommand;
import dev.schizo.client.settings.JsonConfigurable;
import dev.schizo.client.settings.options.PresetCategory;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.schizo.client.config.ConfigJson;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import net.fabricmc.loader.api.FabricLoader;

public final class ConfigurationManager implements ClientAccess {
   public static final Path ROOT_DIRECTORY;
   public static final Path PRESETS_DIRECTORY;
   public static final Path SPAMMER_DIRECTORY;
   public static final Path KILLSAY_DIRECTORY;
   public static final Path TEXTURES_DIRECTORY;
   public static final Path MAPS_DIRECTORY;
   public static final Path CHUNKS_DIRECTORY;
   public static final Path SOUNDS_DIRECTORY;
   public static final Path SHADERS_DIRECTORY;
   public static final Path GAME_PANEL_UNLOCK_MARKER_PATH;
   private static final List<Path> directories;
   private final ConfigurationBackupManager backupManager = new ConfigurationBackupManager(ROOT_DIRECTORY);
   private final ModulePresetCodec modulePresetCodec = new ModulePresetCodec();
   private final Map<PresetCategory, PresetRegistry> presetRegistries = new HashMap<>();
   private final BundledResourceInstaller bundledResources = new BundledResourceInstaller();
   private final PresetUndoState presetUndoState = new PresetUndoState();
   private final ConfigurableRegistry configurables = new ConfigurableRegistry();
   private final ConfigurationSaveGate saveGate = new ConfigurationSaveGate();
   // Accessed only under the save gate's exclusive I/O lock.
   private boolean applyingImport;

   public ModulePresetCodec getModulePresetCodec() {
      return this.modulePresetCodec;
   }

   public ConfigurationBackupManager getBackupManager() {
      return this.backupManager;
   }

   public List<String> getConfigurableNames() {
      List<String> names = new ArrayList<>();
      for (JsonConfigurable configurable : this.configurables) {
         names.add(configurable.getConfigName());
      }
      return List.copyOf(names);
   }

   public boolean isRegisteredConfig(String configName) {
      return configName != null && this.getConfigurableNames().contains(configName);
   }

   /** Session-specific persistence protection, not a revalidation of disk contents. */
   public ConfigurationSaveGate.SaveProtection getSaveProtection(String configName) {
      return this.saveGate.getSaveProtection(configName);
   }

   public PresetUndoState getPresetUndoState() {
      return this.presetUndoState;
   }

   public void load() {
      // Reject snapshots throughout the entire reload, including between config files.
      this.saveGate.invalidatePendingAndRun(() -> {
         if (this.applyingImport) throw new IllegalStateException("Cannot reload during a configuration import");
         this.loadCurrentStateLocked();
      });
   }

   private void loadCurrentStateLocked() {
      directories.clear();
      directories.addAll(List.of(ROOT_DIRECTORY, PRESETS_DIRECTORY, SPAMMER_DIRECTORY, KILLSAY_DIRECTORY,
         TEXTURES_DIRECTORY, MAPS_DIRECTORY, SOUNDS_DIRECTORY, SHADERS_DIRECTORY, CHUNKS_DIRECTORY));
      for (PresetCategory category : PresetCategory.values()) directories.add(category.getDirectory());

      this.prepareDirectories();
      if (!isSafeRootDirectory()) {
         ClientAccess.logger.error("Skipping configuration load because the data root is not a real directory");
         return;
      }

      try {

         this.saveGate.loadAndProtectOnFailure("socials.json", LegacySocialMigration::migrate);
      } catch (Exception migrationFailure) {
         ClientAccess.logger.error("Could not migrate legacy social data; social saves suspended until restart", migrationFailure);
      }

      Iterator<?> configurableIterator = this.configurables.iterator();

      while (configurableIterator.hasNext()) {
         JsonConfigurable configurable = (JsonConfigurable)configurableIterator.next();

         String configName = configurable.getConfigName();
         try {
            this.saveGate.loadAndProtectOnFailure(configName, () -> {
               Path configPath = ConfigPathGuard.resolveForRead(ROOT_DIRECTORY, configName);
               // Only confirmed absence is a normal first-run configuration.
               if (!Files.notExists(configPath, LinkOption.NOFOLLOW_LINKS)) {
                  String configText = ConfigFileReader.readUtf8(configPath, (int)ConfigurationBackupManager.MAX_CONFIG_BYTES);
                  JsonObject configJson = ConfigJson.parseObject(configText);
                  configurable.validateForLoad(configJson);
                  JsonStateTransaction.apply(
                     configurable::toJson,
                     configurable::fromJson,
                     configJson
                  );
                  int issueCount = 0;
                  if (configurable instanceof ModuleRegistry moduleRegistry) {
                     issueCount = moduleRegistry.getLastConfigLoadReport().totalIssueCount();
                  } else if (configurable instanceof HudModuleRegistry hudModuleRegistry) {
                     issueCount = hudModuleRegistry.getLastConfigLoadReport().totalIssueCount();
                  }
                  if (issueCount > 0) {
                     this.saveGate.protectConfig(configName);
                     ClientAccess.logger.warn(
                        "Loaded {} with {} invalid module configuration values; preserving the source until restart",
                        configName, issueCount
                     );
                  }
               }
            });
         } catch (Exception loadFailure) {
            ClientAccess.logger.error("Could not load configuration {}; saves to this file are suspended until restart",
               configName, loadFailure);
         }
      }

      this.presetUndoState.clear();
      for (PresetCategory presetCategory : PresetCategory.values()) {
         PresetRegistry presetRegistry = new PresetRegistry(presetCategory);
         this.presetRegistries.put(presetCategory, presetRegistry);

         presetRegistry.loadPresets();
      }
   }

   private static void createDirectoryTreeNoFollow(Path root, Path destination) throws IOException {
      ConfigPathGuard.ensureDirectory(root, destination);
   }

   public void prepareDirectories() {
      try {
         if (Files.isSymbolicLink(ROOT_DIRECTORY)) throw new IOException("Configuration root must not be a symbolic link");
         Files.createDirectories(ROOT_DIRECTORY);
         if (!Files.isDirectory(ROOT_DIRECTORY, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Configuration root is not a real directory");
      } catch (IOException failure) {
         ClientAccess.logger.error("Could not prepare configuration root {}", ROOT_DIRECTORY, failure);
         return;
      }
      try {
         LegacyDirectoryMigration.Result result = LegacyDirectoryMigration.moveDirectory(ROOT_DIRECTORY, "autoez", "killsay");
         if (result == LegacyDirectoryMigration.Result.MOVED) ClientAccess.logger.info("Migrated legacy autoez directory to killsay");
         else if (result == LegacyDirectoryMigration.Result.TARGET_EXISTS) ClientAccess.logger.warn("Leaving legacy autoez directory in place because killsay already exists");
         else if (result == LegacyDirectoryMigration.Result.UNSAFE_SOURCE) ClientAccess.logger.warn("Leaving legacy autoez directory in place because it contains unsafe entries");
      } catch (IOException | IllegalArgumentException failure) {
         ClientAccess.logger.warn("Could not migrate legacy autoez directory", failure);
      }
      for (Path path : directories) {
         try {
            createDirectoryTreeNoFollow(ROOT_DIRECTORY, path);
         } catch (IOException failure) {
            ClientAccess.logger.warn("Could not create configuration directory {}", path.getFileName(), failure);
         }
      }
      this.bundledResources.installMissingResources();
   }

   static {

      Path parentDirectory = FabricLoader.getInstance().getGameDir();

      ROOT_DIRECTORY = dev.schizo.client.config.ClientDataDirectory.migrateLegacy(parentDirectory.resolve("schizo"));
      parentDirectory = ROOT_DIRECTORY;

      PRESETS_DIRECTORY = parentDirectory.resolve("presets");
      parentDirectory = ROOT_DIRECTORY;

      SPAMMER_DIRECTORY = parentDirectory.resolve("spammer");
      parentDirectory = ROOT_DIRECTORY;

      KILLSAY_DIRECTORY = parentDirectory.resolve("killsay");
      parentDirectory = ROOT_DIRECTORY;

      TEXTURES_DIRECTORY = parentDirectory.resolve("textures");
      parentDirectory = ROOT_DIRECTORY;

      MAPS_DIRECTORY = parentDirectory.resolve("maps");
      parentDirectory = ROOT_DIRECTORY;

      CHUNKS_DIRECTORY = parentDirectory.resolve("chunks");
      parentDirectory = ROOT_DIRECTORY;

      SOUNDS_DIRECTORY = parentDirectory.resolve("sounds");
      parentDirectory = ROOT_DIRECTORY;

      SHADERS_DIRECTORY = parentDirectory.resolve("shaders");

      GAME_PANEL_UNLOCK_MARKER_PATH = ROOT_DIRECTORY.resolve(".game-panel-unlocked");
      directories = new ArrayList<>();
   }

   public PresetRegistry getPresetRegistry(PresetCategory category) {
      return this.presetRegistries.get(category);
   }

   private static boolean isSafeRootDirectory() {
      return !Files.isSymbolicLink(ROOT_DIRECTORY)
         && Files.isDirectory(ROOT_DIRECTORY, LinkOption.NOFOLLOW_LINKS);
   }

   /**
    * Restore is an on-disk recovery operation: in-memory config remains live until restart.
    * Prevent pending and future saves from overwriting the recovered file this session.
    */
   public void restoreBackup(String configName, String backupFileName) throws IOException {
      if (!this.isRegisteredConfig(configName)) {
         throw new IllegalArgumentException("Unknown configuration: " + configName);
      }
      this.saveGate.restoreAndProtect(
         configName,
         () -> {
            if (this.applyingImport) throw new IOException("Cannot restore during a configuration import");
            this.backupManager.restoreBackup(configName, backupFileName);
         }
      );
   }

   /** Prevents snapshots/publications of intermediate import or rollback state. */
   public void applyConfigImport(Runnable operation) {
      this.saveGate.invalidatePendingAndRun(() -> {
         if (this.applyingImport) throw new IllegalStateException("Configuration import is already active");
         this.applyingImport = true;
         try {
            operation.run();
         } finally {
            this.applyingImport = false;
         }
      });
   }

   /** A failed rollback must never replace the last known on-disk configuration. */
   public void protectAfterFailedImport(String configName) {
      this.saveGate.protectConfig(configName);
      ClientAccess.logger.error("Configuration import rollback failed; preserving {} until restart", configName);
   }

   public void saveAsyncSnapshot() {
      if (!isSafeRootDirectory()) {
         ClientAccess.logger.error("Skipping configuration save because the data root is not a real directory");
         return;
      }
      if (PanicCommand.unloaded) {
         return;
      }

      long saveVersion = this.saveGate.reserveAsyncSave();
      if (saveVersion == ConfigurationSaveGate.NO_ASYNC_SAVE) {
         return;
      }

      boolean submitted = false;
      try {
         List<ConfigSnapshot> snapshots = new ArrayList<>();
         Iterator<?> configurableIterator = this.configurables.iterator();
         while (configurableIterator.hasNext()) {
            JsonConfigurable configurable = (JsonConfigurable)configurableIterator.next();
            if (this.saveGate.isSaveSuspended(configurable.getConfigName())) {
               continue;
            }
            if (SafeModePersistencePolicy.shouldPreserve(SafeModeManager.GLOBAL.isActive(), configurable.getConfigName())) {
               ClientAccess.logger.info("Preserving {} while Safe Mode is active", configurable.getConfigName());
               continue;
            }
            try {
               JsonElement serialized = configurable.toJson();
               snapshots.add(new ConfigSnapshot(configurable.getConfigName(), serialized.getAsJsonObject().deepCopy()));
            } catch (Exception snapshotFailure) {
               ClientAccess.logger.error("Could not snapshot configuration {}", configurable.getConfigName(), snapshotFailure);
            }
         }

         if (snapshots.isEmpty()) {
            return;
         }
         List<ConfigSnapshot> detachedSnapshots = List.copyOf(snapshots);
         try {
            ClientAccess.executorService.submit(() -> this.writeSnapshots(detachedSnapshots, saveVersion));
            submitted = true;
         } catch (RejectedExecutionException shutdownRace) {
            ClientAccess.logger.debug("Skipping asynchronous configuration save because the worker executor is shutting down");
         }
      } finally {
         if (!submitted) {
            this.saveGate.abandonAsyncSave(saveVersion);
         }
      }
   }

   /** Stops new asynchronous saves before client shutdown begins. */
   public void beginShutdown() {
      this.saveGate.closeAsyncSaves();
   }

   private void writeSnapshots(List<ConfigSnapshot> snapshots, long saveVersion) {
      this.saveGate.runIfCurrent(
         saveVersion,
         () -> this.writeSnapshotsLocked(snapshots)
      );
   }

   private void writeSnapshotsLocked(List<ConfigSnapshot> snapshots) {
      if (!isSafeRootDirectory()) {
         ClientAccess.logger.error("Skipping configuration save because the data root is not a real directory");
         return;
      }
      Gson gsonSnapshot = ClientAccess.gson;
      for (ConfigSnapshot snapshot : snapshots) {
         if (this.saveGate.isSaveSuspended(snapshot.name())
            || SafeModePersistencePolicy.shouldPreserve(SafeModeManager.GLOBAL.isActive(), snapshot.name())) {
            continue;
         }
         try {
            Path configPath = ConfigPathGuard.resolveForWrite(ROOT_DIRECTORY, snapshot.name());
            BackedUpConfigWriter.writeAfterBackup(
               configPath,
               gsonSnapshot.toJson(snapshot.json()),
               () -> this.backupManager.backupBeforeSave(snapshot.name())
            );
         } catch (Exception saveFailure) {
            ClientAccess.logger.error("Could not save configuration {}", snapshot.name(), saveFailure);
         }
      }
   }

   private record ConfigSnapshot(String name, JsonObject json) {
   }

   public void save() {
      if (!isSafeRootDirectory()) {
         ClientAccess.logger.error("Skipping configuration save because the data root is not a real directory");
         return;
      }
      if (PanicCommand.unloaded) {
         return;
      }

      this.saveGate.invalidatePendingAndRun(() -> {
         if (!this.applyingImport) this.saveCurrentStateLocked();
      });
   }

   private void saveCurrentStateLocked() {
      if (!isSafeRootDirectory()) {
         ClientAccess.logger.error("Skipping configuration save because the data root is not a real directory");
         return;
      }

      Iterator<?> configurableIterator = this.configurables.iterator();
      while (configurableIterator.hasNext()) {
         JsonConfigurable configurable = (JsonConfigurable)configurableIterator.next();
         if (this.saveGate.isSaveSuspended(configurable.getConfigName())) {
            continue;
         }
         if (SafeModePersistencePolicy.shouldPreserve(SafeModeManager.GLOBAL.isActive(), configurable.getConfigName())) {
            ClientAccess.logger.info("Preserving {} while Safe Mode is active", configurable.getConfigName());
            continue;
         }

         try {
            Path configPath = ConfigPathGuard.resolveForWrite(ROOT_DIRECTORY, configurable.getConfigName());
            Gson gsonSnapshot = ClientAccess.gson;
            JsonElement serialized = configurable.toJson();
            JsonObject object = serialized.getAsJsonObject();
            BackedUpConfigWriter.writeAfterBackup(
               configPath,
               gsonSnapshot.toJson(object),
               () -> this.backupManager.backupBeforeSave(configurable.getConfigName())
            );
         } catch (Exception saveFailure) {
            ClientAccess.logger.error("Could not save configuration {}", configurable.getConfigName(), saveFailure);
         }
      }
   }

}
