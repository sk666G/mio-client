/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.bootstrap;

import dev.schizo.client.managers.ModuleRegistry;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.client.DiscordModule;
import dev.schizo.client.modules.client.NotificationsModule;
import dev.schizo.client.modules.client.FontsModule;
import dev.schizo.client.modules.client.CapesModule;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.modules.combat.ArrowsModule;
import dev.schizo.client.modules.combat.AutoClickerModule;
import dev.schizo.client.modules.combat.AutoCrystalModule;
import dev.schizo.client.modules.combat.NoHitDelayModule;
import dev.schizo.client.modules.exploit.MultiTaskModule;
import dev.schizo.client.modules.exploit.FastLatencyModule;
import dev.schizo.client.modules.exploit.PingSpoofModule;
import dev.schizo.client.modules.exploit.ReachModule;
import dev.schizo.client.modules.exploit.TridentModule;
import dev.schizo.client.modules.misc.AntiQuitModule;
import dev.schizo.client.modules.misc.AutoReconnectModule;
import dev.schizo.client.modules.misc.BetterChatModule;
import dev.schizo.client.modules.misc.ExtraTabModule;
import dev.schizo.client.modules.misc.NoNarratorModule;
import dev.schizo.client.modules.misc.NoPacketKickModule;
import dev.schizo.client.modules.misc.SwingModule;
import dev.schizo.client.modules.movement.ElytraFlyModule;
import dev.schizo.client.modules.movement.FireworksModule;
import dev.schizo.client.modules.movement.EntityControlModule;
import dev.schizo.client.modules.movement.FastClimbModule;
import dev.schizo.client.modules.movement.FastWebModule;
import dev.schizo.client.modules.movement.HighJumpModule;
import dev.schizo.client.modules.movement.JesusModule;
import dev.schizo.client.modules.movement.NoJumpDelayModule;
import dev.schizo.client.modules.movement.NoSlowModule;
import dev.schizo.client.modules.movement.SprintModule;
import dev.schizo.client.modules.movement.VelocityModule;
import dev.schizo.client.modules.player.AutoEatModule;
import dev.schizo.client.modules.player.FreecamModule;
import dev.schizo.client.modules.player.ScaffoldModule;
import dev.schizo.client.modules.player.NameProtectModule;
import dev.schizo.client.modules.render.AmbienceModule;
import dev.schizo.client.modules.render.AnimationsModule;
import dev.schizo.client.modules.render.BlurModule;
import dev.schizo.client.modules.render.CrosshairModule;
import dev.schizo.client.modules.render.NameTagsModule;
import dev.schizo.client.modules.render.ChamsModule;
import dev.schizo.client.modules.render.ESPModule;
import dev.schizo.client.modules.render.FreeLookModule;
import dev.schizo.client.modules.render.GlintModule;
import dev.schizo.client.modules.render.NoRenderModule;
import dev.schizo.client.modules.render.TooltipsModule;
import dev.schizo.client.modules.render.SkyboxModule;
import dev.schizo.client.modules.render.ViewClipModule;
import dev.schizo.client.modules.render.ShaderModule;
import dev.schizo.client.modules.render.ViewModelModule;
import dev.schizo.client.modules.render.XrayModule;
import dev.schizo.client.modules.render.ZoomModule;
import dev.schizo.client.modules.render.NoBobModule;
import java.util.Objects;

/** Cached module references consumed by mixin hooks without adding synthetic methods to Minecraft classes. */
public final class MixinModuleRegistry {
   private static volatile ModuleRegistry moduleRegistry;
   private static final ClassValue<Module> moduleCache = new ClassValue<>() {
      @Override
      protected Module computeValue(Class<?> moduleType) {
         ModuleRegistry registry = moduleRegistry;
         if (registry == null) {
            throw new IllegalStateException("Mixin module registry has not been bound yet: " + moduleType.getSimpleName());
         }
         return Objects.requireNonNull(
            registry.getModule(moduleType),
            "Required module is not registered: " + moduleType.getSimpleName()
         );
      }
   };

   private MixinModuleRegistry() {}

   public static <T extends Module> T getModule(Class<T> moduleType) {
      Objects.requireNonNull(moduleType, "Module type is required");
      return moduleType.cast(moduleCache.get(moduleType));
   }

   public static volatile NoSlowModule blockNoslow;
   public static volatile NoPacketKickModule connectionNoPacketKickModule;
   public static volatile PingSpoofModule connectionPingSpoofModule;
   public static volatile ReachModule liquidBlockReach;
   public static volatile FastWebModule webBlockFastWebModule;
   public static volatile NoSlowModule slimeBlockNoslow;
   public static volatile NoSlowModule sweetBerryBushBlockNoSlowModule;
   public static volatile NoSlowModule honeyBlockNoSlowModule;
   public static volatile UIModule minecraftUiModule;
   public static volatile MultiTaskModule minecraftMultiTaskModule;
   public static volatile AutoEatModule minecraftAutoEatModule;
   public static volatile AntiQuitModule minecraftAntiQuitModule;
   public static volatile NoHitDelayModule minecraftNoHitDelayModule;
   public static volatile AutoClickerModule minecraftAutoClickerModule;
   public static volatile ArrowsModule minecraftArrowsModule;
   public static volatile AutoCrystalModule minecraftAutoCrystalModule;
   public static volatile NoRenderModule minecraftNoRenderModule;
   public static volatile DiscordModule minecraftDiscordModule;
   public static volatile TooltipsModule bundleContentsTooltipsModule;
   public static volatile FastLatencyModule clientPacketFastLatency;
   public static volatile NoRenderModule clientPacketNoRender;
   public static volatile NoRenderModule clientLevelNoRender;
   public static volatile NoRenderModule fogNoRender;
   public static volatile SkyboxModule fogSkybox;
   public static volatile SprintModule localPlayerSprint;
   public static volatile ZoomModule gameZoom;
   public static volatile NoRenderModule gameNoRender;
   public static volatile ShaderModule gameShader;
   public static volatile FreecamModule gameFreecam;
   public static volatile FreeLookModule gameFreeLook;
   public static volatile ViewModelModule gameViewModel;
   public static volatile NoBobModule gameNoBob;
   public static volatile HUDModule gameHud;
   public static volatile AmbienceModule levelAmbience;
   public static volatile ViewClipModule levelViewClip;
   public static volatile NoRenderModule levelNoRender;
   public static volatile FreecamModule levelFreecam;
   public static volatile SkyboxModule levelSkybox;
   public static volatile ChamsModule levelChams;
   public static volatile NoSlowModule entityNoSlowModule;
   public static volatile ElytraFlyModule entityElytraFlyModule;
   public static volatile FreecamModule entityFreecamModule;
   public static volatile VelocityModule entityVelocityModule;
   public static volatile FreeLookModule entityFreelook;
   public static volatile NoRenderModule entityNoRenderModule;
   public static volatile ElytraFlyModule livingEntityEfly;
   public static volatile NoJumpDelayModule livingEntityNoJumpDelayModule;
   public static volatile JesusModule livingEntityJesusModule;
   public static volatile SwingModule livingEntitySwing;
   public static volatile FastClimbModule livingEntityFastClimbModule;
   public static volatile HighJumpModule livingEntityHighJumpModule;
   public static volatile TridentModule tridentItemTridentModule;
   public static volatile ChamsModule textureTransformChamsModule;
   public static volatile GlintModule renderTypeColorGlintModule;
   public static volatile ChamsModule renderTypeColorChamsGlintModule;
   public static volatile NoRenderModule materialNoRenderModule;
   public static volatile EntityControlModule mobEntityControlModule;
   public static volatile ScaffoldModule playerScaffoldModule;
   public static volatile SprintModule playerSprintModule;
   public static volatile ReachModule playerReachModule;
   public static volatile NoSlowModule playerNoSlowModule;
   public static volatile NoNarratorModule gameNarratorNoNarrator;
   public static volatile ExtraTabModule guiExtraTab;
   public static volatile CrosshairModule guiCrosshair;
   public static volatile NameTagsModule entityRendererNameTags;
   public static volatile NameProtectModule abstractClientPlayerNameProtect;
   public static volatile CapesModule abstractClientPlayerCapes;
   public static volatile BlurModule screenBlur;
   public static volatile AnimationsModule renderAnimations;
   public static volatile ESPModule renderEsp;
   public static volatile XrayModule renderXray;
   public static volatile BetterChatModule chatBetterChat;
   public static volatile NotificationsModule chatNotifications;
   public static volatile FontsModule clientFonts;
   public static volatile FireworksModule entityFireworks;
   public static volatile AutoReconnectModule disconnectAutoReconnect;

   private static <T extends Module> T requireModule(ModuleRegistry registry, Class<T> type) {
      return type.cast(Objects.requireNonNull(registry.getModule(type),
         "Required module is not registered: " + type.getSimpleName()));
   }

   public static synchronized void bind(ModuleRegistry registry) {
      Objects.requireNonNull(registry, "Module registry is not initialized");
      ModuleRegistry existingRegistry = moduleRegistry;
      if (existingRegistry == registry) return;
      if (existingRegistry != null) {
         throw new IllegalStateException("Mixin module registry cannot be rebound to a different module registry");
      }
      // Resolve and type-check every required dependency before publishing any field.
      // Missing modules must leave the previous (unbound) state untouched.
      NoSlowModule resolvedNoSlowModule = requireModule(registry, NoSlowModule.class);
      NoPacketKickModule resolvedNoPacketKickModule = requireModule(registry, NoPacketKickModule.class);
      PingSpoofModule resolvedPingSpoofModule = requireModule(registry, PingSpoofModule.class);
      ReachModule resolvedReachModule = requireModule(registry, ReachModule.class);
      FastWebModule resolvedFastWebModule = requireModule(registry, FastWebModule.class);
      UIModule resolvedUIModule = requireModule(registry, UIModule.class);
      MultiTaskModule resolvedMultiTaskModule = requireModule(registry, MultiTaskModule.class);
      AutoEatModule resolvedAutoEatModule = requireModule(registry, AutoEatModule.class);
      AntiQuitModule resolvedAntiQuitModule = requireModule(registry, AntiQuitModule.class);
      NoHitDelayModule resolvedNoHitDelayModule = requireModule(registry, NoHitDelayModule.class);
      AutoClickerModule resolvedAutoClickerModule = requireModule(registry, AutoClickerModule.class);
      ArrowsModule resolvedArrowsModule = requireModule(registry, ArrowsModule.class);
      AutoCrystalModule resolvedAutoCrystalModule = requireModule(registry, AutoCrystalModule.class);
      NoRenderModule resolvedNoRenderModule = requireModule(registry, NoRenderModule.class);
      DiscordModule resolvedDiscordModule = requireModule(registry, DiscordModule.class);
      TooltipsModule resolvedTooltipsModule = requireModule(registry, TooltipsModule.class);
      FastLatencyModule resolvedFastLatencyModule = requireModule(registry, FastLatencyModule.class);
      SkyboxModule resolvedSkyboxModule = requireModule(registry, SkyboxModule.class);
      SprintModule resolvedSprintModule = requireModule(registry, SprintModule.class);
      ZoomModule resolvedZoomModule = requireModule(registry, ZoomModule.class);
      ShaderModule resolvedShaderModule = requireModule(registry, ShaderModule.class);
      FreecamModule resolvedFreecamModule = requireModule(registry, FreecamModule.class);
      FreeLookModule resolvedFreeLookModule = requireModule(registry, FreeLookModule.class);
      ViewModelModule resolvedViewModelModule = requireModule(registry, ViewModelModule.class);
      NoBobModule resolvedNoBobModule = requireModule(registry, NoBobModule.class);
      HUDModule resolvedHUDModule = requireModule(registry, HUDModule.class);
      AmbienceModule resolvedAmbienceModule = requireModule(registry, AmbienceModule.class);
      ViewClipModule resolvedViewClipModule = requireModule(registry, ViewClipModule.class);
      ChamsModule resolvedChamsModule = requireModule(registry, ChamsModule.class);
      ElytraFlyModule resolvedElytraFlyModule = requireModule(registry, ElytraFlyModule.class);
      VelocityModule resolvedVelocityModule = requireModule(registry, VelocityModule.class);
      NoJumpDelayModule resolvedNoJumpDelayModule = requireModule(registry, NoJumpDelayModule.class);
      JesusModule resolvedJesusModule = requireModule(registry, JesusModule.class);
      SwingModule resolvedSwingModule = requireModule(registry, SwingModule.class);
      FastClimbModule resolvedFastClimbModule = requireModule(registry, FastClimbModule.class);
      HighJumpModule resolvedHighJumpModule = requireModule(registry, HighJumpModule.class);
      TridentModule resolvedTridentModule = requireModule(registry, TridentModule.class);
      GlintModule resolvedGlintModule = requireModule(registry, GlintModule.class);
      EntityControlModule resolvedEntityControlModule = requireModule(registry, EntityControlModule.class);
      ScaffoldModule resolvedScaffoldModule = requireModule(registry, ScaffoldModule.class);
      NoNarratorModule resolvedNoNarratorModule = requireModule(registry, NoNarratorModule.class);
      ExtraTabModule resolvedExtraTabModule = requireModule(registry, ExtraTabModule.class);
      CrosshairModule resolvedCrosshairModule = requireModule(registry, CrosshairModule.class);
      NameTagsModule resolvedNameTagsModule = requireModule(registry, NameTagsModule.class);
      NameProtectModule resolvedNameProtectModule = requireModule(registry, NameProtectModule.class);
      CapesModule resolvedCapesModule = requireModule(registry, CapesModule.class);
      BlurModule resolvedBlurModule = requireModule(registry, BlurModule.class);
      AnimationsModule resolvedAnimationsModule = requireModule(registry, AnimationsModule.class);
      ESPModule resolvedESPModule = requireModule(registry, ESPModule.class);
      XrayModule resolvedXrayModule = requireModule(registry, XrayModule.class);
      BetterChatModule resolvedBetterChatModule = requireModule(registry, BetterChatModule.class);
      FontsModule resolvedFontsModule = requireModule(registry, FontsModule.class);
      FireworksModule resolvedFireworksModule = requireModule(registry, FireworksModule.class);
      AutoReconnectModule resolvedAutoReconnectModule = requireModule(registry, AutoReconnectModule.class);
      NotificationsModule resolvedNotificationsModule = requireModule(registry, NotificationsModule.class);

      // All lookups succeeded; the registry is immutable during bootstrap.
      blockNoslow = resolvedNoSlowModule;
      connectionNoPacketKickModule = resolvedNoPacketKickModule;
      connectionPingSpoofModule = resolvedPingSpoofModule;
      liquidBlockReach = resolvedReachModule;
      webBlockFastWebModule = resolvedFastWebModule;
      slimeBlockNoslow = resolvedNoSlowModule;
      sweetBerryBushBlockNoSlowModule = resolvedNoSlowModule;
      honeyBlockNoSlowModule = resolvedNoSlowModule;
      minecraftUiModule = resolvedUIModule;
      minecraftMultiTaskModule = resolvedMultiTaskModule;
      minecraftAutoEatModule = resolvedAutoEatModule;
      minecraftAntiQuitModule = resolvedAntiQuitModule;
      minecraftNoHitDelayModule = resolvedNoHitDelayModule;
      minecraftAutoClickerModule = resolvedAutoClickerModule;
      minecraftArrowsModule = resolvedArrowsModule;
      minecraftAutoCrystalModule = resolvedAutoCrystalModule;
      minecraftNoRenderModule = resolvedNoRenderModule;
      minecraftDiscordModule = resolvedDiscordModule;
      bundleContentsTooltipsModule = resolvedTooltipsModule;
      clientPacketFastLatency = resolvedFastLatencyModule;
      clientPacketNoRender = resolvedNoRenderModule;
      clientLevelNoRender = resolvedNoRenderModule;
      fogNoRender = resolvedNoRenderModule;
      fogSkybox = resolvedSkyboxModule;
      localPlayerSprint = resolvedSprintModule;
      gameZoom = resolvedZoomModule;
      gameNoRender = resolvedNoRenderModule;
      gameShader = resolvedShaderModule;
      gameFreecam = resolvedFreecamModule;
      gameFreeLook = resolvedFreeLookModule;
      gameViewModel = resolvedViewModelModule;
      gameNoBob = resolvedNoBobModule;
      gameHud = resolvedHUDModule;
      levelAmbience = resolvedAmbienceModule;
      levelViewClip = resolvedViewClipModule;
      levelNoRender = resolvedNoRenderModule;
      levelFreecam = resolvedFreecamModule;
      levelSkybox = resolvedSkyboxModule;
      levelChams = resolvedChamsModule;
      entityNoSlowModule = resolvedNoSlowModule;
      entityElytraFlyModule = resolvedElytraFlyModule;
      entityFreecamModule = resolvedFreecamModule;
      entityVelocityModule = resolvedVelocityModule;
      entityFreelook = resolvedFreeLookModule;
      entityNoRenderModule = resolvedNoRenderModule;
      livingEntityEfly = resolvedElytraFlyModule;
      livingEntityNoJumpDelayModule = resolvedNoJumpDelayModule;
      livingEntityJesusModule = resolvedJesusModule;
      livingEntitySwing = resolvedSwingModule;
      livingEntityFastClimbModule = resolvedFastClimbModule;
      livingEntityHighJumpModule = resolvedHighJumpModule;
      tridentItemTridentModule = resolvedTridentModule;
      textureTransformChamsModule = resolvedChamsModule;
      renderTypeColorGlintModule = resolvedGlintModule;
      renderTypeColorChamsGlintModule = resolvedChamsModule;
      materialNoRenderModule = resolvedNoRenderModule;
      mobEntityControlModule = resolvedEntityControlModule;
      playerScaffoldModule = resolvedScaffoldModule;
      playerSprintModule = resolvedSprintModule;
      playerReachModule = resolvedReachModule;
      playerNoSlowModule = resolvedNoSlowModule;
      gameNarratorNoNarrator = resolvedNoNarratorModule;
      guiExtraTab = resolvedExtraTabModule;
      guiCrosshair = resolvedCrosshairModule;
      entityRendererNameTags = resolvedNameTagsModule;
      abstractClientPlayerNameProtect = resolvedNameProtectModule;
      abstractClientPlayerCapes = resolvedCapesModule;
      screenBlur = resolvedBlurModule;
      renderAnimations = resolvedAnimationsModule;
      renderEsp = resolvedESPModule;
      renderXray = resolvedXrayModule;
      chatBetterChat = resolvedBetterChatModule;
      clientFonts = resolvedFontsModule;
      entityFireworks = resolvedFireworksModule;
      disconnectAutoReconnect = resolvedAutoReconnectModule;
      chatNotifications = resolvedNotificationsModule;
      moduleRegistry = registry;
   }
}
