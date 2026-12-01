/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.LocalPlayerTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.managers.WorldStateManager;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.options.HudAnchor;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

public class MetricsModule extends HudWidgetModule {
   private static final Comparator<HudTextRow> METRIC_WIDTH_COMPARATOR =
      Comparator.comparingDouble(row -> -row.sortWidth());

   private final Setting<Boolean> speedSetting;
   private final Setting<Boolean> bpsSetting;
   private final Setting<Boolean> tpsSetting;
   private final Setting<Boolean> pingSetting;
   private final Setting<Boolean> fpsSetting;
   private final Setting<Boolean> averageFpsSetting;
   private final Setting<Boolean> frameTimeSetting;
   private final Setting<Boolean> averageFrameTimeSetting;
   private final Setting<Boolean> onePercentLowSetting;
   private final Setting<Boolean> oneTenthPercentLowSetting;
   private final Setting<Boolean> frameVarianceSetting;
   private final Setting<Boolean> hitchesSetting;
   private final Setting<Boolean> serverBrandSetting;
   private final Setting<Boolean> durabilitySetting;
   private final Setting<Boolean> shulkersSetting;
   private final Setting<Boolean> chestSetting;
   private final Setting<Boolean> doubleChestSetting;
   private final List<HudTextRow> metricRows;
   private final HudListWork.IntPairCache<Component> durabilityLabel = new HudListWork.IntPairCache<>();
   private int chestAndBarrelCount;
   private int shulkerCount;

   private static Component formatStackDurability(int maximumDamage, int damage) {
      int remainingDurability = maximumDamage - damage;
      float remainingFraction = (float)remainingDurability / maximumDamage;
      Color durabilityColor = ColorUtils.redToGreen(remainingFraction);
      int textColor = durabilityColor.hashCode();
      double fractionForNaNCheck = remainingFraction;
      if (Double.isNaN(fractionForNaNCheck)) {
         textColor = -1;
      }
      String text = String.valueOf(remainingDurability);
      MutableComponent component = Component.literal(text);
      int colorArgument = textColor;
      return Component.literal("Durability ").append(component.withColor(colorArgument));
   }

   private Component getHeldItemDurability() {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      Component previous = this.durabilityLabel.last();
      if (player == null) {
         return previous != null ? previous : Component.literal("Durability ");
      }
      ItemStack heldStack = player.getMainHandItem();
      int maximumDamage = heldStack.getMaxDamage();
      if (maximumDamage == 0 && previous != null) return previous;
      return this.durabilityLabel.get(maximumDamage, heldStack.getDamageValue(), MetricsModule::formatStackDurability);
   }


   @Override
   public void onEnable() {
      this.metricRows.clear();
      List<HudTextRow> rowsForRegistration = this.metricRows;
      Supplier<Component> speedBps = speedMetric(true);
      Supplier<Component> speedKmh = speedMetric(false);
      HudTextRow speedRow = new HudTextRow(() -> this.bpsSetting.getValue() ? speedBps.get() : speedKmh.get(),
         this.speedSetting::getValue);
      HudTextRow tpsRow = decimalMetric("TPS %s%.2f", () -> ClientContext.serverStateManager.getTickRate(),
         true, this.tpsSetting::getValue);
      HudTextRow pingRow = integerMetric("Ping ", () -> ClientContext.serverStateManager.getLatencyMillis(),
         "ms", this.pingSetting::getValue);
      HudTextRow fpsRow = integerMetric("FPS ", () -> ClientContext.frameTiming.getFramesPerSecond(),
         "", this.fpsSetting::getValue);
      HudTextRow averageFpsRow = decimalMetric("AvgFPS %s%.1f", () -> ClientContext.frameTiming.getAverageFramesPerSecond(),
         false, this.averageFpsSetting::getValue);
      HudTextRow frameTimeRow = decimalMetric("Frame %s%.2fms", () -> ClientContext.frameTiming.getFrameTimeMillis(),
         false, this.frameTimeSetting::getValue);
      HudTextRow averageFrameTimeRow = decimalMetric("AvgFrame %s%.2fms", () -> ClientContext.frameTiming.getAverageFrameTimeMillis(),
         false, this.averageFrameTimeSetting::getValue);
      HudTextRow onePercentLowRow = decimalMetric("1%% Low %s%.0f", () -> ClientContext.frameTiming.getOnePercentLowFramesPerSecond(),
         false, this.onePercentLowSetting::getValue);
      HudTextRow oneTenthPercentLowRow = decimalMetric("0.1%% Low %s%.0f", () -> ClientContext.frameTiming.getOneTenthPercentLowFramesPerSecond(),
         false, this.oneTenthPercentLowSetting::getValue);
      HudTextRow frameVarianceRow = decimalMetric("FrameVariance %s%.2fms²", () -> ClientContext.frameTiming.getFrameTimeVarianceMillisSquared(),
         false, this.frameVarianceSetting::getValue);
      HudTextRow hitchesRow = new HudTextRow(HudListWork.reuseDecimalLabel(
         () -> ClientContext.frameTiming.getStuttersPerSecond(),
         value -> Component.literal("Hitches %s%d/s".formatted(ChatFormatting.WHITE, (int)value))),
         this.hitchesSetting::getValue);
      HudTextRow serverBrandRow = new HudTextRow(HudListWork.reuseLabel(() -> {
         ClientPacketListener connection = ClientAccess.schizoMinecraft.getConnection();
         String brand = connection == null ? null : connection.serverBrand();
         return brand == null ? "N/A" : brand;
      }, brand -> Component.literal("ServerBrand " + ChatFormatting.WHITE + brand)),
         this.serverBrandSetting::getValue);
      HudTextRow durabilityRow = new HudTextRow(
         this::getHeldItemDurability,
         () -> {
            Setting<Boolean> durabilityOption = this.durabilitySetting;
            Boolean showDurability = durabilityOption.getValue();
            if (!showDurability) {
               return false;
            }
            LocalPlayer player = ClientAccess.schizoMinecraft.player;
            return player != null && player.getMainHandItem().isDamageableItem();
         }
      );
      HudTextRow chestRow = integerMetric("Chests ", () -> this.chestAndBarrelCount,
         "", this.chestSetting::getValue);
      HudTextRow shulkerRow = integerMetric("Shulkers ", () -> this.shulkerCount,
         "", this.shulkersSetting::getValue);

      rowsForRegistration.addAll(List.of(
         speedRow, tpsRow, pingRow, fpsRow, averageFpsRow, frameTimeRow, averageFrameTimeRow,
         onePercentLowRow, oneTenthPercentLowRow, frameVarianceRow, hitchesRow, serverBrandRow,
         durabilityRow, chestRow, shulkerRow
      ));
   }

   @Override
   public void onDisable() {
      this.clearSessionState();
   }

   @EventHandler
   private void onMinecraftDisconnect(MinecraftDisconnectEvent event) {
      this.clearSessionState();
   }

   private void clearSessionState() {
      this.durabilityLabel.clear();
      this.chestAndBarrelCount = 0;
      this.shulkerCount = 0;
   }

   @EventHandler
   private void onLocalPlayerTickEvent(LocalPlayerTickEvent ignoredEvent) {
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      for (HudTextRow row : this.metricRows) row.refreshSortWidth(font, identity);
      HudListWork.sortIfNeeded(this.metricRows, METRIC_WIDTH_COMPARATOR);
      this.shulkerCount = this.chestAndBarrelCount = 0;
      boolean countChests = this.chestSetting.getValue();
      boolean countShulkers = this.shulkersSetting.getValue();
      if (countChests || countShulkers) {
         WorldStateManager worldTracker = ClientContext.worldStateManager;
         countContainers(this, worldTracker, countChests, countShulkers);
      }
   }

   private static HudTextRow decimalMetric(String format, DoubleSupplier source, boolean normalizeComma, Supplier<?> visible) {
      return new HudTextRow(HudListWork.reuseDecimalLabel(source, value -> {
         // The original sources are floats; preserve Float formatter rounding.
         String text = format.formatted(ChatFormatting.WHITE, (float)value);
         return Component.literal(normalizeComma ? text.replace(",", ".") : text);
      }), visible);
   }

   private static HudTextRow integerMetric(String prefix, IntSupplier source, String suffix, Supplier<?> visible) {
      return new HudTextRow(HudListWork.reuseIntLabel(source,
         value -> Component.literal(formatColoredInteger(prefix, value, suffix))), visible);
   }

   static String formatColoredInteger(String prefix, int value, String suffix) {
      return prefix + ChatFormatting.WHITE + value + suffix;
   }

   private static Supplier<Component> speedMetric(boolean bps) {
      String format = "Speed %s%.2f" + (bps ? "b/s" : "km/h");
      double divisor = bps ? 3.6D : 1.0D;
      return HudListWork.reuseDecimalLabel(
         () -> ClientContext.movementSpeedTracker.getDisplaySpeed() / divisor,
         value -> Component.literal(format.formatted(ChatFormatting.WHITE, value).replace(",", ".")));
   }

   private static void countContainers(
      MetricsModule owner, WorldStateManager worldTracker, boolean countChests, boolean countShulkers
   ) {
      for (BlockEntity blockEntity : worldTracker.getBlockEntities()) {
         if (countChests && (blockEntity instanceof ChestBlockEntity || blockEntity instanceof BarrelBlockEntity)) {
            owner.chestAndBarrelCount++;
         }

         if (countShulkers && blockEntity instanceof ShulkerBoxBlockEntity) {
            owner.shulkerCount++;
         }
      }

      if (countChests && owner.doubleChestSetting.getValue()) {
         int combinedContainerCount = owner.chestAndBarrelCount;
         owner.chestAndBarrelCount = combinedContainerCount / 2;
      }
   }

   private static String[] createAliases() {
      String[] aliases = new String[2];
      aliases[0] = "infohud";
      aliases[1] = "info";
      return aliases;
   }

   public MetricsModule() {
      super("Metrics", createAliases());

      this.speedSetting = this.add(new BooleanSetting("Speed", true).markVisibilityDependency());
      this.bpsSetting = this.add(new BooleanSetting("BPS", false).dependsOn(new Setting<?>[]{this.speedSetting}));
      this.tpsSetting = this.add(new BooleanSetting("TPS", true));
      this.pingSetting = this.add(new BooleanSetting("Ping", true));
      this.fpsSetting = this.add(new BooleanSetting("FPS", true));
      this.averageFpsSetting = this.add(new BooleanSetting("AverageFPS", false));
      this.frameTimeSetting = this.add(new BooleanSetting("FrameTime", false));
      this.averageFrameTimeSetting = this.add(new BooleanSetting("AverageFrameTime", false));
      this.onePercentLowSetting = this.add(new BooleanSetting("OnePercentLow", false));
      this.oneTenthPercentLowSetting = this.add(new BooleanSetting("OneTenthPercentLow", false));
      this.frameVarianceSetting = this.add(new BooleanSetting("FrameVariance", false));
      this.hitchesSetting = this.add(new BooleanSetting("Hitches", false));
      this.serverBrandSetting = this.add(new BooleanSetting("ServerBrand", true));
      this.durabilitySetting = this.add(new BooleanSetting("Durability", false));
      this.shulkersSetting = this.add(new BooleanSetting("Shulkers", false));
      this.chestSetting = this.add(new BooleanSetting("Chest", false).markVisibilityDependency());
      this.doubleChestSetting = this.add(new BooleanSetting("Double", false).dependsOn(new Setting<?>[]{this.chestSetting}));
      this.metricRows = new ArrayList<>();
      this.setRenderer(
         new HudTextListRenderer(this, this.metricRows)
      );

      this.getRenderer()
         .setAnchor(HudAnchor.BOTTOM_RIGHT);
   }
}
