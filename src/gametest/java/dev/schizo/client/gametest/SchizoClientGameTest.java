package dev.schizo.client.gametest;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.schizo.client.ClientContext;
import dev.schizo.client.render.GuiProjectionUtils;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.MeshBuffer;
import dev.schizo.client.render.MeshDrawContext;
import com.mojang.blaze3d.systems.RenderSystem;
import org.joml.Matrix4f;
import dev.schizo.client.events.bus.EventFailureTracker;
import dev.schizo.client.gui.screens.ClickGuiScreen;
import dev.schizo.client.gui.screens.ExpeditionScreen;
import dev.schizo.client.gui.screens.HudLayoutPreviewScreen;
import dev.schizo.client.gui.screens.CommandPaletteScreen;
import dev.schizo.client.gui.screens.HudEditorScreen;
import dev.schizo.client.gui.screens.HealthCenterScreen;
import dev.schizo.client.gui.screens.PerformanceCenterScreen;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.modules.misc.StashEntry;
import dev.schizo.client.utils.inventory.TemporaryHotbarSelection;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;

@SuppressWarnings("UnstableApiUsage")
public final class SchizoClientGameTest implements FabricClientGameTest {
   private static void verifyProjectionRestoration() {
      var previousBuffer = RenderSystem.getProjectionMatrixBuffer();
      var previousType = RenderSystem.getProjectionType();
      var previousModelView = new Matrix4f(RenderSystem.getModelViewMatrix());
      var failure = new IllegalStateException("Intentional render failure");
      try (var outer = GuiProjectionUtils.openGuiProjection()) {
         var guiBuffer = RenderSystem.getProjectionMatrixBuffer();
         try (var inner = GuiProjectionUtils.openGuiProjection()) {
            if (RenderSystem.getProjectionMatrixBuffer() != guiBuffer) {
               throw new AssertionError("Nested GUI projection replaced the active slice");
            }
         }
         if (RenderSystem.getProjectionMatrixBuffer() != guiBuffer) {
            throw new AssertionError("Closing a nested GUI projection restored too early");
         }
         throw failure;
      } catch (IllegalStateException actual) {
         if (actual != failure || actual.getSuppressed().length != 0) {
            throw actual;
         }
      }
      if (RenderSystem.getProjectionMatrixBuffer() != previousBuffer
         || RenderSystem.getProjectionType() != previousType
         || !RenderSystem.getModelViewMatrix().equals(previousModelView)) {
         throw new IllegalStateException("GUI projection did not restore incoming render state");
      }
   }

   private static void verifyGuiFlushRecovery() {
      var lines = (MeshBuffer) GuiDrawUtils.getLineVertices();
      var pose = new com.mojang.blaze3d.vertex.PoseStack();
      GuiDrawUtils.fillRect(pose, 2, 2, 12, 12, java.awt.Color.WHITE);
      lines.getBuilder();
      try {
         GuiDrawUtils.flush(null, true);
         throw new AssertionError("GUI flush unexpectedly accepted a missing render type");
      } catch (NullPointerException expected) {
         if (lines.isBuilding()) {
            throw new IllegalStateException("Failed quad flush left the line batch queued", expected);
         }
      }
      GuiDrawUtils.flush(false);
   }

   private static void verifyMeshDrawOwnership() {
      MeshBuffer buffer = MeshBuffer.create(256).setFormat(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      var previousRenderType = MeshDrawContext.getRenderType();
      try (var storage = buffer.getBuilder().buffer) {
         buffer.addVertex(1, 2, 3).setColor(0xFFFFFFFF);
         try (var mesh = buffer.build()) {
            MeshDrawContext.setRenderType(null);
            try {
               MeshDrawContext.draw(mesh);
               throw new AssertionError("Mesh draw unexpectedly accepted a missing render type");
            } catch (NullPointerException expected) {
               try {
                  mesh.vertexBuffer();
                  throw new AssertionError("Failed mesh draw retained its vertex storage", expected);
               } catch (IllegalStateException released) {
                  // The lone mesh result was released, invalidating its generation.
               }
            }
         }
      } finally {
         MeshDrawContext.setRenderType(previousRenderType);
      }
   }

   private static void verifyMeshRecovery() {
      MeshBuffer buffer = MeshBuffer.create(256).setFormat(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      try (var storage = buffer.getBuilder().buffer) {
         buffer.addVertex(1, 2, 3).setColor(0xFFFFFFFF);
         try (var earlier = buffer.build()) {
            int expectedBytes = earlier.vertexBuffer().remaining();
            buffer.addVertex(4, 5, 6);
            try {
               buffer.build();
               throw new AssertionError("Incomplete color vertex unexpectedly built");
            } catch (IllegalStateException expected) {
               if (buffer.isBuilding()) {
                  throw new IllegalStateException("Failed mesh batch remained queued", expected);
               }
            }
            buffer.addVertex(7, 8, 9).setColor(0xFFFFFFFF);
            try (var recovered = buffer.build()) {
               if (recovered.vertexBuffer().remaining() != expectedBytes
                  || recovered.vertexBuffer().getFloat(0) != 7
                  || earlier.vertexBuffer().getFloat(0) != 1) {
                  throw new IllegalStateException("Mesh recovery corrupted a live or subsequent batch");
               }
            }
         }
      }
   }

   /** Explicitly choosing red must not leave synced or rainbow UI colors active. */
   private static void verifyExplicitRedPalette(ClientGameTestContext context) {
      context.runOnClient(minecraft -> {
         var ui = ClientContext.getModule(UIModule.class);
         var notifications = ClientContext.getModule(dev.schizo.client.modules.client.NotificationsModule.class);
         var original = ui.toJson().deepCopy();
         var oldWatermark = notifications.watermarkSetting.toJson().deepCopy();
         var oldBrackets = notifications.bracketsSetting.toJson().deepCopy();
         var colors = java.util.List.of(ui.colorSetting, ui.backgroundSetting, ui.buttonSetting, ui.enabledSetting,
            ui.tintSetting, ui.gradientColorSetting, ui.textColorSetting, ui.enabledColorSetting);
         try {
            // Exercise the real configuration loader, not only the pure migration helper.
            ui.paletteSetting.setValue(UIModule.PaletteChoice.MIO);
            var modernPurple = ui.toJson().getAsJsonObject();
            ui.fromJson(modernPurple);
            if (!modernPurple.equals(ui.toJson())) {
               throw new IllegalStateException("Deliberately selected modern purple did not round trip");
            }
            var legacyPurple = modernPurple.deepCopy();
            legacyPurple.remove("uiPaletteRevision");
            ui.fromJson(legacyPurple);
            if (!ui.getLastConfigLoadIssues().isEmpty()
               || ui.paletteSetting.getValue() != UIModule.PaletteChoice.ZIO_RED
               || !ui.snapshotPalette().equals(UIModule.PaletteChoice.ZIO_RED.getPalette())
               || !new java.awt.Color(159, 0, 0, 255).equals(ui.textColorSetting.getValue())
               || !new java.awt.Color(126, 0, 0, 255).equals(ui.enabledColorSetting.getValue())) {
               throw new IllegalStateException("Actual UI loader did not upgrade stock legacy purple");
            }
            var historicalRed = ui.toJson().getAsJsonObject();
            historicalRed.remove("uiPaletteRevision");
            historicalRed.getAsJsonObject("settings").addProperty("Palette", "Mio");
            ui.fromJson(historicalRed);
            historicalRed.getAsJsonObject("settings").addProperty("Palette", "Custom");
            historicalRed.addProperty("uiPaletteRevision", 1);
            if (!ui.getLastConfigLoadIssues().isEmpty() || !historicalRed.equals(ui.toJson())) {
               throw new IllegalStateException("Actual UI loader overwrote historical named red");
            }
            dev.schizo.client.ClientAccess.logger.info("Legacy purple upgrade and historical red preservation passed through actual UI loader.");
            ui.paletteSetting.setValue(UIModule.PaletteChoice.CUSTOM);
            for (var setting : colors) {
               var color = (dev.schizo.client.settings.ColorSetting)setting;
               color.setValue(java.awt.Color.MAGENTA);
               color.setRainbow(true);
               color.setSynced(true);
            }
            ui.paletteSetting.setValue(UIModule.PaletteChoice.ZIO_RED);
            if (!ui.snapshotPalette().equals(UIModule.PaletteChoice.ZIO_RED.getPalette())
               || !new java.awt.Color(159, 0, 0, 255).equals(ui.textColorSetting.getValue())
               || !new java.awt.Color(126, 0, 0, 255).equals(ui.enabledColorSetting.getValue())) {
               throw new IllegalStateException("Explicit Zio Red selection did not restore fixed reference colors");
            }
            for (var setting : colors) {
               var color = (dev.schizo.client.settings.ColorSetting)setting;
               if (color.isStoredRainbow() || color.isSynced()) {
                  throw new IllegalStateException("Explicit Zio Red left a dynamic color override active");
               }
            }
         } finally {
            ui.fromJson(original);
            notifications.watermarkSetting.fromJson(oldWatermark);
            notifications.bracketsSetting.fromJson(oldBrackets);
         }
         if (!original.equals(ui.toJson())) {
            throw new IllegalStateException("Explicit red palette test failed to restore original UI");
         }
         dev.schizo.client.ClientAccess.logger.info("Explicit Zio Red selection overrides dynamic UI colors.");
      });
   }

   /** Exercise a legacy visual-only import in the initialized client, then restore its preferences. */
   private static void verifyLegacyRedUiImport(ClientGameTestContext context) {
      var original = new AtomicReference<com.google.gson.JsonElement>();
      var input = com.google.gson.JsonParser.parseString("""
         {"key":344,"state":"toggle","mouse":false,"drawn":false,"settings":{
            "Reset":true,"Style":"Slim","AnimSpeed":1.0,"Scale":1.0,
            "Snow":true,"Games":true,"Descriptions":true,"Language":"English",
            "Settings":true,"Aero":false,"Gradient":true,"Line":true,"Binds":true,"Gear":true,
            "Hover":true,"HoverSound":{"name":"hover","category":"system"},"HoverVolume":0.5,
            "LeftClick":true,"LeftClickSound":{"name":"click","category":"system"},"LeftClickVolume":0.5,
            "RightClick":true,"RightClickSound":{"name":"rclick","category":"system"},"RightClickVolume":0.5,
            "TextColor":{"rgba":[159,0,0,255],"rainbow":false,"sync":false},
            "EnabledColor":{"rgba":[126,0,0,255],"rainbow":false,"sync":false},
            "Color":{"rgba":[138,0,0,130],"rainbow":false,"sync":false},
            "BgColor":{"rgba":[12,12,12,180],"rainbow":false,"sync":false},
            "BgButton":{"rgba":[255,0,0,255],"rainbow":false,"sync":false},
            "BgEnabled":{"rgba":[93,0,0,90],"rainbow":false,"sync":false},
            "Tint":{"rgba":[0,0,0,122],"rainbow":false,"sync":false},
            "GradientColor":{"rgba":[128,0,0,87],"rainbow":false,"sync":false}
         }}
         """);
      try {
         context.runOnClient(minecraft -> {
            var ui = ClientContext.getModule(UIModule.class);
            original.set(ui.toJson().deepCopy());
            ui.fromJson(input);
            if (!ui.getLastConfigLoadIssues().isEmpty()
               || ui.paletteSetting.getValue() != UIModule.PaletteChoice.CUSTOM
               || ui.styleSetting.getValue() != UIModule.StyleChoice.SLIM
               || !ui.snapshotPalette().equals(UIModule.PaletteChoice.ZIO_RED.getPalette())
               || !new java.awt.Color(159, 0, 0, 255).equals(ui.textColorSetting.getValue())
               || !new java.awt.Color(126, 0, 0, 255).equals(ui.enabledColorSetting.getValue())) {
               throw new IllegalStateException("Legacy red UI import did not preserve the reference colors");
            }
            var roundTrip = ui.toJson().deepCopy();
            var expected = input.getAsJsonObject();
            var actual = roundTrip.getAsJsonObject();
            for (String key : java.util.List.of("key", "state", "mouse", "drawn")) {
               if (!expected.get(key).equals(actual.get(key))) {
                  throw new IllegalStateException("Legacy red UI metadata mismatch: " + key);
               }
            }
            var actualSettings = actual.getAsJsonObject("settings");
            for (var entry : expected.getAsJsonObject("settings").entrySet()) {
               String key = entry.getKey();
               // Obsolete mini-game preference is deliberately ignored on legacy imports.
               if ("Games".equals(key)) {
                  if (actualSettings.has(key)) throw new IllegalStateException("Removed mini-game setting survived import");
                  continue;
               }
               // The current client unregisters snow outside its winter season.
               if ("Snow".equals(key) && !actualSettings.has(key)
                  && ui.getSettings().stream().noneMatch(setting -> "Snow".equals(setting.getConfigName()))) {
                  continue;
               }
               if (!entry.getValue().equals(actualSettings.get(key))) {
                  throw new IllegalStateException("Legacy red UI setting mismatch: " + key);
               }
            }
            ui.fromJson(roundTrip);
            if (!ui.getLastConfigLoadIssues().isEmpty() || !roundTrip.equals(ui.toJson())) {
               throw new IllegalStateException("Legacy red UI settings failed a serialization round trip");
            }
         });
         context.waitTicks(8);
         context.runOnClient(minecraft -> {
            var gui = (ClickGuiScreen)minecraft.screen;
            if (gui.getPanels().stream().anyMatch(panel -> !(panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel))
               || gui.getPanels().size() != java.util.Arrays.stream(dev.schizo.client.modules.ModuleCategory.values())
                  .filter(category -> category != dev.schizo.client.modules.ModuleCategory.HUD).count()) {
               throw new IllegalStateException("Legacy Games preference introduced an unwanted panel or changed category count");
            }
            dev.schizo.client.ClientAccess.logger.info("Category-only ClickGUI verified; obsolete Games preference ignored.");
            // Fabric may reset the GameTest directory during startup, so seed the
            // marker in the actual initialized client directory before construction.
            var marker = dev.schizo.client.managers.ConfigurationManager.ROOT_DIRECTORY.resolve(".game-panel-unlocked");
            boolean created = false;
            try {
               if (!java.nio.file.Files.exists(marker, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                  java.nio.file.Files.createFile(marker);
                  created = true;
               }
               var fresh = new ClickGuiScreen();
               if (fresh.getPanels().size() != gui.getPanels().size()
                  || fresh.getPanels().stream().anyMatch(panel -> !(panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel))
                  || !java.nio.file.Files.exists(marker, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                  throw new IllegalStateException("Obsolete mini-game marker affected ClickGUI construction");
               }
               dev.schizo.client.ClientAccess.logger.info("Obsolete mini-game unlock marker ignored by ClickGUI constructor.");
            } catch (java.io.IOException failure) {
               throw new IllegalStateException("Could not verify obsolete mini-game marker", failure);
            } finally {
               if (created) {
                  try {
                     java.nio.file.Files.deleteIfExists(marker);
                  } catch (java.io.IOException failure) {
                     throw new IllegalStateException("Could not remove test marker", failure);
                  }
               }
            }
         });
         context.takeScreenshot("schizo-clickgui-zio-red");
      } finally {
         context.runOnClient(minecraft -> {
            if (original.get() == null) return;
            var ui = ClientContext.getModule(UIModule.class);
            ui.fromJson(original.get());
            if (!ui.getLastConfigLoadIssues().isEmpty() || !original.get().equals(ui.toJson())) {
               throw new IllegalStateException("Legacy red UI test failed to restore the previous settings");
            }
         });
      }
      context.waitTicks(8);
      dev.schizo.client.ClientAccess.logger.info("Legacy red UI import and round trip passed.");
   }

   /** Exercise the production splash drawing path at deterministic progress values. */
   private static final class LoadingEvidenceScreen extends Screen {
      private final float progress;

      private LoadingEvidenceScreen(float progress) {
         super(net.minecraft.network.chat.Component.literal("Loading renderer test"));
         this.progress = progress;
      }

      @Override
      public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float delta) {
         dev.schizo.client.render.LoadingOverlayRenderer.render(graphics, 1F, 1F, 0.75F, false);
         int width = graphics.guiWidth();
         int height = graphics.guiHeight();
         int halfBar = Math.max(2, Math.min(150, width / 3));
         int left = width / 2 - halfBar;
         int right = width / 2 + halfBar;
         int y = height * 3 / 4;
         dev.schizo.client.render.LoadingOverlayRenderer.renderProgress(
            graphics, left, y, right, y + 10, progress, 1F);
      }

      @Override
      public boolean isPauseScreen() {
         return false;
      }
   }

   private static void verifyLoadingRendererEvidence(ClientGameTestContext context) {
      try {
         context.setScreen(() -> new LoadingEvidenceScreen(0.5F));
         context.waitTicks(5);
         context.takeScreenshot("schizo-loading-renderer-half");
         context.setScreen(() -> new LoadingEvidenceScreen(1F));
         context.waitTicks(5);
         context.takeScreenshot("schizo-loading-renderer-full");
      } finally {
         context.setScreen(() -> null);
      }
      context.waitTicks(2);
      dev.schizo.client.ClientAccess.logger.info("Loading renderer evidence captured.");
   }

   @Override
   public void runTest(ClientGameTestContext context) {
      if ("verify-disarmed".equals(System.getenv("SCHIZO_SAFE_MODE_SMOKE"))) {
         context.runOnClient(minecraft -> {
            if (dev.schizo.client.config.SafeModeManager.GLOBAL.isActive()) {
               throw new IllegalStateException("Safe Mode remained active after restarting without its marker");
            }
            var module = ClientContext.getModule(dev.schizo.client.modules.render.CrosshairModule.class);
            if (!module.isToggled()) throw new IllegalStateException("Enabled module preference was not restored after Safe Mode");
            module.disable();
            if (module.isToggled()) throw new IllegalStateException("Test module could not be disabled after Safe Mode");
            var armor = ClientContext.getModule(dev.schizo.client.modules.hud.ArmorModule.class);
            var watermark = ClientContext.getModule(dev.schizo.client.modules.hud.WatermarkModule.class);
            if (!armor.isToggled() || watermark.isToggled()) {
               throw new IllegalStateException("Saved HUD preferences were not restored after Safe Mode");
            }
            armor.disable();
            ClientContext.configurationManager.save();
            try {
               var hudPath = dev.schizo.client.managers.ConfigurationManager.ROOT_DIRECTORY.resolve("hud.json");
               var hud = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(hudPath)).getAsJsonObject();
               if (hud.getAsJsonObject("Armor").get("enabled").getAsBoolean()) {
                  throw new IllegalStateException("Normal HUD saving did not resume after Safe Mode");
               }
            } catch (java.io.IOException failure) {
               throw new IllegalStateException("Could not verify normal HUD saving", failure);
            }
         });
         return;
      }
      if ("1".equals(System.getenv("SCHIZO_SAFE_MODE_SMOKE"))) {
         context.runOnClient(minecraft -> {
            var safeMode = dev.schizo.client.config.SafeModeManager.GLOBAL;
            if (!safeMode.isActive() || !safeMode.status().armed()) {
               throw new IllegalStateException("Safe Mode marker did not activate Safe Mode at startup");
            }
            var module = ClientContext.getModule(dev.schizo.client.modules.render.CrosshairModule.class);
            if (module.isToggled()) throw new IllegalStateException("Module was enabled in Safe Mode");
            module.enable();
            if (module.isToggled()) throw new IllegalStateException("Safe Mode allowed module enablement");
            var armor = ClientContext.getModule(dev.schizo.client.modules.hud.ArmorModule.class);
            var watermark = ClientContext.getModule(dev.schizo.client.modules.hud.WatermarkModule.class);
            if (armor.isToggled() || watermark.isToggled()) {
               throw new IllegalStateException("HUD widget was enabled in Safe Mode");
            }
            armor.enable();
            if (armor.isToggled()) throw new IllegalStateException("Safe Mode allowed HUD enablement");
            try {
               var path = dev.schizo.client.managers.ConfigurationManager.ROOT_DIRECTORY.resolve("modules.json");
               byte[] original = java.nio.file.Files.readAllBytes(path);
               var config = com.google.gson.JsonParser.parseString(new String(original, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
               if (!config.getAsJsonObject("Crosshair").get("enabled").getAsBoolean()) {
                  throw new IllegalStateException("Safe Mode fixture did not contain an enabled test module");
               }
               var hudPath = dev.schizo.client.managers.ConfigurationManager.ROOT_DIRECTORY.resolve("hud.json");
               byte[] originalHud = java.nio.file.Files.readAllBytes(hudPath);
               var hud = com.google.gson.JsonParser.parseString(new String(originalHud, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
               if (!hud.getAsJsonObject("Armor").get("enabled").getAsBoolean()
                  || hud.getAsJsonObject("Watermark").get("enabled").getAsBoolean()) {
                  throw new IllegalStateException("Safe Mode fixture did not contain the intended HUD preferences");
               }
               ClientContext.configurationManager.saveAsyncSnapshot();
               ClientContext.configurationManager.save();
               if (!java.util.Arrays.equals(originalHud, java.nio.file.Files.readAllBytes(hudPath))) {
                  throw new IllegalStateException("Safe Mode changed the HUD configuration");
               }
               if (!java.util.Arrays.equals(original, java.nio.file.Files.readAllBytes(path))) {
                  throw new IllegalStateException("Safe Mode changed the module configuration");
               }
               if (!safeMode.disarmForNextStartup() || !safeMode.isActive()) {
                  throw new IllegalStateException("Safe Mode did not remain active after disarming");
               }
            } catch (java.io.IOException failure) {
               throw new IllegalStateException("Could not verify Safe Mode configuration preservation", failure);
            }
         });
         return;
      }
      String restartPass = System.getenv("SCHIZO_RESTART_SMOKE_PASS");
      long failuresBefore = EventFailureTracker.GLOBAL.totalFailures();
      AtomicReference<ClientLevel> firstLevel = new AtomicReference<>();
      AtomicReference<LocalPlayer> firstPlayer = new AtomicReference<>();
      AtomicReference<com.google.gson.JsonElement> originalContextProfiles = new AtomicReference<>();
      AtomicReference<com.google.gson.JsonElement> originalStashes = new AtomicReference<>();

      try (TestSingleplayerContext singleplayer = GameTestWorlds.create(context)) {
         singleplayer.getClientWorld().waitForChunksRender();
         context.waitTicks(5);

         context.runOnClient(minecraft -> {
            if (minecraft.level == null || minecraft.player == null) {
               throw new IllegalStateException("Singleplayer world did not initialize");
            }
            if (ClientContext.moduleRegistry == null
               || ClientContext.configurationManager == null
               || ClientContext.taskScheduler == null
               || ClientContext.frameTiming == null) {
               throw new IllegalStateException("Schizo client services are incomplete");
            }
            firstLevel.set(minecraft.level);
            firstPlayer.set(minecraft.player);
            if ("2".equals(restartPass)) {
               var preferences = ClientContext.modulePreferencesRegistry;
               var module = ClientContext.getModule(UIModule.class);
               if (!preferences.removeFavorite(module)) {
                  throw new IllegalStateException("UI favorite was not restored after restart");
               }
               if (!module.reducedMotionSetting.getValue()
                  || !dev.schizo.client.gui.UiMotionPolicy.isReducedMotion()) {
                  throw new IllegalStateException("Reduced motion was not restored and applied after restart");
               }
               module.reducedMotionSetting.setValue(false);
               var layout = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL;
               if (!new dev.schizo.client.config.FloatingPanelPreferences.Position(0.25, 0.75).equals(layout.get("CLIENT"))
                  || !layout.isCollapsed("CLIENT")
                  || !layout.order().equals(java.util.List.of("RENDER", "CLIENT"))) {
                  throw new IllegalStateException("Floating category layout was not restored after restart");
               }
               // Keep the loaded layout until the actual ClickGUI has initialized.
            }
         });

         context.runOnClient(minecraft -> {
            var profiles = ClientContext.contextProfileRegistry;
            if (profiles == null) {
               throw new IllegalStateException("Context profile registry is unavailable");
            }
            originalContextProfiles.set(profiles.toJson().deepCopy());
            profiles.clearRules();
            if (!profiles.setEnabled(true) || !profiles.isEnabled()) {
               throw new IllegalStateException("Context profiles did not enable in an initialized client");
            }
         });
         context.waitTicks(2);
         context.runOnClient(minecraft -> {
            var profiles = ClientContext.contextProfileRegistry;
            if ("No context profile has been applied yet".equals(profiles.getCurrentContextDescription())) {
               throw new IllegalStateException("Context profiles did not observe the active client context");
            }
            if (!profiles.previewCurrentRules().isEmpty()) {
               throw new IllegalStateException("Cleared context profile registry unexpectedly selected rules");
            }
            if (!profiles.setEnabled(false) || profiles.isEnabled()) {
               throw new IllegalStateException("Context profiles did not restore cleanly on disable");
            }
            com.google.gson.JsonElement original = originalContextProfiles.get();
            if (original == null) {
               throw new IllegalStateException("Context profile test did not capture the original configuration");
            }
            profiles.fromJson(original.deepCopy());
            if (!profiles.toJson().equals(original)) {
               throw new IllegalStateException("Context profile configuration was not restored after lifecycle test");
            }
         });
         context.waitTicks(1);

         context.runOnClient(minecraft -> {
            verifyScissorOwnership();
            verifyMeshRecovery();
            verifyMeshDrawOwnership();
            verifyGuiFlushRecovery();
            verifyProjectionRestoration();
            dev.schizo.client.render.ShaderRuntimeAcceptance.verify();
         });

         verifyLoadingRendererEvidence(context);
         context.getInput().pressKey(GLFW.GLFW_KEY_RIGHT_SHIFT);
         context.waitForScreen(ClickGuiScreen.class);
         context.waitTicks(3);
         awaitClientScreenEntry(context);
         if ("2".equals(restartPass)) {
            context.runOnClient(minecraft -> {
               var gui = (ClickGuiScreen)minecraft.screen;
               var layout = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL;
               var categories = gui.getPanels().stream()
                  .filter(p -> p instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel)
                  .map(p -> (dev.schizo.client.gui.panels.ModuleCategoryPanel)p).toList();
               var client = categories.stream().filter(p -> p.category.name().equals("CLIENT")).findFirst().orElseThrow();
               var render = categories.stream().filter(p -> p.category.name().equals("RENDER")).findFirst().orElseThrow();
               double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(gui.getGuiScale());
               double spanX = Math.max(0, minecraft.getWindow().getGuiScaledWidth() / scale - client.getWidth());
               double spanY = Math.max(0, gui.panelPositionBottom(client) - client.getHeaderHeight());
               var expected = new dev.schizo.client.config.FloatingPanelPreferences.Position(0.25, 0.75);
               if (client.getX() != expected.restoreX(spanX) || client.getY() != expected.restoreY(spanY)
                  || client.isExpanded() || categories.indexOf(render) >= categories.indexOf(client)) {
                  throw new IllegalStateException("Restarted ClickGUI did not apply saved position, collapse or stacking order");
               }
               if (!expected.equals(layout.get("CLIENT")) || !layout.isCollapsed("CLIENT")
                  || !layout.order().equals(java.util.List.of("RENDER", "CLIENT"))) {
                  throw new IllegalStateException("Opening the restored ClickGUI rewrote the saved layout");
               }
               dev.schizo.client.ClientAccess.logger.info("Restarted ClickGUI applied persisted position, collapse and stacking order.");
            });
            context.takeScreenshot("schizo-clickgui-restored-layout");
            context.runOnClient(minecraft -> {
               dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.clear();
               ((ClickGuiScreen)minecraft.screen).reflowPanelPositions();
               ClientContext.configurationManager.save();
            });
            context.waitTicks(2);
         }
         context.runOnClient(minecraft -> {
            var ui = ClientContext.getModule(UIModule.class);
            if (ui.paletteSetting.getValue() != UIModule.PaletteChoice.ZIO_RED
               || !ui.snapshotPalette().equals(UIModule.PaletteChoice.ZIO_RED.getPalette())
               || !new java.awt.Color(159, 0, 0, 255).equals(ui.textColorSetting.getValue())
               || !new java.awt.Color(126, 0, 0, 255).equals(ui.enabledColorSetting.getValue())) {
               throw new IllegalStateException("Startup GUI is not the shipped Zio Red palette before test import");
            }
            dev.schizo.client.ClientAccess.logger.info("Startup Zio Red palette verified before test import.");
         });
         context.takeScreenshot("schizo-clickgui");
         verifyLegacyRedUiImport(context);
         verifyExplicitRedPalette(context);
         verifyFloatingScaleGeometry(context);
         verifyFloatingWindowResize(context);
         verifyFloatingScrollReachability(context);
         verifyFontLifecycle(context);
         verifyKeyboardFocusCancellation(context);

         context.runOnClient(minecraft -> {
            ClickGuiScreen studio = (ClickGuiScreen)minecraft.screen;
            if (studio.getSelectedPanelName().isBlank() || studio.getPanels().size() < 7) {
               throw new IllegalStateException("Studio categories are unavailable");
            }
            if (studio.getPanels().stream().anyMatch(p -> p.isDocked())) {
               throw new IllegalStateException("ClickGUI must use floating category panels");
            }
            if (studio.getPanels().stream().map(p -> p.getX()).distinct().count() < 7) {
               throw new IllegalStateException("Initial floating categories overlap horizontally");
            }
            var panel = studio.getPanels().get(1);
            String expectedCategory = panel.getName();
            double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(studio.getGuiScale());
            var categoryClick = new MouseButtonEvent((panel.getX() + 10) * scale,
               (panel.getY() + 5) * scale, new MouseButtonInfo(0, 0));
            studio.mouseClicked(categoryClick, false);
            if (!panel.isDragging()) throw new IllegalStateException("Floating category header did not capture drag");
            studio.mouseReleased(categoryClick);
            if (panel.isDragging() || !studio.getSelectedPanelName().equals(expectedCategory)) {
               throw new IllegalStateException("Floating category selection or drag release failed");
            }
            if (studio.isSearchVisible()) throw new IllegalStateException("Idle GUI displays permanent search chrome");
            // A saved bottom-edge category must move above temporary search without rewriting its layout.
            var prefs = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL;
            var savedLayout = prefs.toJson().deepCopy();
            var bottomPanel = studio.getPanels().stream()
               .filter(p -> p instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel)
               .map(p -> (dev.schizo.client.gui.panels.ModuleCategoryPanel)p).findFirst().orElseThrow();
            try {
               String id = bottomPanel.category.name();
               prefs.put(id, new dev.schizo.client.config.FloatingPanelPreferences.Position(0.5, 1.0));
               prefs.setCollapsed(id, false);
               studio.reflowPanelPositions();
               int idleY = bottomPanel.getY();
               var bottomLayout = prefs.toJson().deepCopy();
               studio.openSearch();
               if (bottomPanel.getY() >= idleY || bottomPanel.getHeight() <= bottomPanel.getHeaderHeight()
                  || bottomPanel.getY() + bottomPanel.getHeight() > studio.panelBottom()) {
                  throw new IllegalStateException("Temporary search obscures the bottom-edge category");
               }
               if (!bottomLayout.equals(prefs.toJson())) {
                  throw new IllegalStateException("Opening search rewrote saved floating layout");
               }
               studio.getSearchBox().setValue("Crosshair");
               studio.setFocused(null);
               studio.getSearchBox().setValue("");
               if (studio.isSearchVisible() || bottomPanel.getY() != idleY || !bottomLayout.equals(prefs.toJson())) {
                  throw new IllegalStateException("Closing search did not restore idle floating geometry");
               }
            } finally {
               studio.setFocused(null);
               studio.getSearchBox().setValue("");
               prefs.fromJson(savedLayout);
               studio.reflowPanelPositions();
            }
            studio.openSearch();
            var searchClick = new MouseButtonEvent(studio.searchBarX() * scale,
               studio.searchBarY() * scale, new MouseButtonInfo(0, 0));
            studio.mouseClicked(searchClick, false);
            studio.mouseReleased(searchClick);
            if (!studio.getSearchBox().isFocused()) {
               throw new IllegalStateException("Studio search did not focus on click");
            }
            studio.getSearchBox().setValue("Crosshair");
            if (!"Render".equalsIgnoreCase(studio.getSelectedPanelName())) {
               throw new IllegalStateException("Studio search failed to select the matching category");
            }
            // Event modifiers are authoritative even for queued/synthetic mouse input.
            var search = studio.getSearchBox();
            search.moveCursorToEnd(false);
            int end = search.getCursorPosition();
            var shiftedClick = new MouseButtonEvent((studio.searchBarX() - 3) * scale,
               studio.searchBarY() * scale, new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_MOD_SHIFT));
            studio.mouseClicked(shiftedClick, false);
            studio.mouseReleased(shiftedClick);
            var selection = (dev.schizo.mixin.EditBoxSelectionAccessor)search;
            if (search.getCursorPosition() != 0 || selection.schizo$getSelectionAnchor() != end
               || !search.getValue().equals("Crosshair")) {
               throw new IllegalStateException("Shift-click did not extend the search selection");
            }
            var plainClick = new MouseButtonEvent(shiftedClick.x(), shiftedClick.y(),
               new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
            studio.mouseClicked(plainClick, false);
            studio.mouseReleased(plainClick);
            if (search.getCursorPosition() != 0 || selection.schizo$getSelectionAnchor() != 0) {
               throw new IllegalStateException("Plain search click did not collapse selection");
            }
            search.setValue("Crosshai");
            search.moveCursorToEnd(false);
            int prefixEnd = search.getCursorPosition();
            search.moveCursorTo(2, true);
            var tab = new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_TAB, 0, 0);
            studio.keyPressed(tab);
            studio.keyReleased(tab);
            if (!search.getValue().equals("Crosshai") || search.getCursorPosition() != 2
               || selection.schizo$getSelectionAnchor() != prefixEnd) {
               throw new IllegalStateException("Tab completion replaced an active search selection");
            }
            search.moveCursorTo(2, false);
            studio.keyPressed(tab);
            studio.keyReleased(tab);
            if (!search.getValue().equals("Crosshai") || search.getCursorPosition() != 2
               || selection.schizo$getSelectionAnchor() != 2) {
               throw new IllegalStateException("Tab completion interrupted a middle-of-query edit");
            }
            search.moveCursorToEnd(false);
            studio.keyPressed(tab);
            studio.keyReleased(tab);
            if (!search.getValue().equalsIgnoreCase("Crosshair")
               || search.getCursorPosition() != search.getValue().length()
               || selection.schizo$getSelectionAnchor() != search.getCursorPosition()) {
               throw new IllegalStateException("Tab failed to complete the query at an unselected end caret");
            }
            studio.getSearchBox().setValue("crossahir");
            if (!"Render".equalsIgnoreCase(studio.getSelectedPanelName())) {
               throw new IllegalStateException("Fuzzy search did not preserve the matching category");
            }
         });
         context.waitTicks(3);
         context.runOnClient(minecraft -> {
            ClickGuiScreen studio = (ClickGuiScreen)minecraft.screen;
            var panel = studio.getPanels().stream()
               .filter(p -> p.getName().equals(studio.getSelectedPanelName())).findFirst().orElseThrow();
            var component = panel.children.stream()
               .filter(c -> c instanceof dev.schizo.client.gui.components.ModuleComponent module
                  && module.getModule().getName().equalsIgnoreCase("Crosshair"))
               .map(c -> (dev.schizo.client.gui.components.ModuleComponent)c).findFirst().orElseThrow();
            double x = panel.getX() + 12;
            double y = panel.getY() + component.getYOffset() + 5;
            if (panel.findVisibleModuleAt(x, y) != component) {
               throw new IllegalStateException("Inspector target is not the visible searched module");
            }
            double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(studio.getGuiScale());
            if (!panel.isDocked()) {
               var module = component.getModule();
               var preferences = ClientContext.modulePreferencesRegistry;
               boolean wasEnabled = module.isToggled();
               boolean wasFavorite = preferences.isFavorite(module);
               // The removed favorite target must behave like ordinary row space.
               double reclaimedX = panel.getX() + panel.getWidth() - 21;
               if (panel.findVisibleModuleAt(reclaimedX, y) != component) {
                  throw new IllegalStateException("Reclaimed row space is not visible");
               }
               var leftClick = new MouseButtonEvent(reclaimedX * scale, y * scale,
                  new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
               try {
                  studio.mouseClicked(leftClick, false);
                  studio.mouseReleased(leftClick);
                  if (module.isToggled() == wasEnabled || preferences.isFavorite(module) != wasFavorite) {
                     throw new IllegalStateException("Removed favorite target intercepted module toggle");
                  }
               } finally {
                  module.setToggled(wasEnabled);
                  if (preferences.isFavorite(module) != wasFavorite) preferences.toggleFavorite(module);
               }
               dev.schizo.client.ClientAccess.logger.info("Floating module row reclaimed favorite space passed.");
            }
            var click = new MouseButtonEvent(x * scale, y * scale, new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_RIGHT, 0));
            studio.mouseClicked(click, false);
            studio.mouseReleased(click);
            if (!component.isOpen()) throw new IllegalStateException("Module settings did not open");
            int expectedHeight = component.getHeight();
            int originalOffset = component.getYOffset();
            int expectedChildY = originalOffset + component.getBaseHeight();
            if (component.layoutAt(originalOffset) != expectedHeight) {
               throw new IllegalStateException("Combined row layout changed measured height");
            }
            for (var child : component.children) {
               if (child.getYOffset() != expectedChildY) {
                  throw new IllegalStateException("Combined row layout changed setting position");
               }
               expectedChildY += child.getHeight();
            }
            dev.schizo.client.ClientAccess.logger.info("Combined module row layout geometry passed.");
         });
         context.waitTicks(10);
         awaitClientScreenEntry(context);
         context.takeScreenshot("schizo-studio-controls");
         context.runOnClient(minecraft -> {
            ClickGuiScreen studio = (ClickGuiScreen)minecraft.screen;
            var panel = studio.getPanels().stream()
               .filter(p -> p.getName().equals(studio.getSelectedPanelName())).findFirst().orElseThrow();
            var component = panel.children.stream()
               .filter(c -> c instanceof dev.schizo.client.gui.components.ModuleComponent module
                  && module.getModule().getName().equalsIgnoreCase("Crosshair"))
               .map(c -> (dev.schizo.client.gui.components.ModuleComponent)c).findFirst().orElseThrow();
            double x = panel.getX() + 12;
            double y = panel.getY() + component.getYOffset() + 5;
            double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(studio.getGuiScale());
            var click = new MouseButtonEvent(x * scale, y * scale, new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_MIDDLE, 0));
            studio.mouseClicked(click, false);
            if (!(minecraft.screen instanceof dev.schizo.client.gui.screens.ModuleInspectorScreen)) {
               throw new IllegalStateException("Middle click failed to open inspector");
            }
         });
         context.waitForScreen(dev.schizo.client.gui.screens.ModuleInspectorScreen.class);
         context.waitTicks(2);
         context.runOnClient(minecraft -> {
            net.minecraft.client.gui.components.EditBox filter = null;
            for (var child : minecraft.screen.children()) {
               if (child instanceof net.minecraft.client.gui.components.EditBox box
                  && box.getMessage().getString().equals("Filter settings")) {
                  filter = box;
                  break;
               }
            }
            if (filter == null) throw new IllegalStateException("Inspector filter missing");
            var event = new MouseButtonEvent(filter.getX() + 4, filter.getY() + 4, new MouseButtonInfo(0, 0));
            minecraft.screen.mouseClicked(event, false);
            minecraft.screen.mouseReleased(event);
            if (!filter.isFocused()) throw new IllegalStateException("Inspector filter did not receive focus");
            filter.setValue("no-such-setting-schizo-qa");
            boolean foundDisabledApply = false;
            for (var child : minecraft.screen.children()) {
               if (child instanceof Button button && button.getMessage().getString().equals("Apply value")) {
                  foundDisabledApply = !button.active;
               }
            }
            if (!foundDisabledApply) throw new IllegalStateException("Empty setting filter must disable apply");
            filter.setValue("");
         });
         context.waitTicks(8);
         context.takeScreenshot("schizo-studio-inspector");
         context.runOnClient(minecraft -> clickButton(minecraft.screen, "Back"));
         context.waitForScreen(ClickGuiScreen.class);
         context.waitTicks(3);
         context.runOnClient(minecraft -> ((ClickGuiScreen)minecraft.screen).getSearchBox().setValue(""));
         context.waitTicks(2);
         // Exercise the actual dock buttons and return path, rather than creating destinations directly.
         Class<?>[] destinations = {HudEditorScreen.class, PerformanceCenterScreen.class,
            ExpeditionScreen.class, HealthCenterScreen.class, dev.schizo.client.gui.screens.ThemeStudioScreen.class,
            dev.schizo.client.gui.screens.QuickAccessScreen.class};
         for (int index = 0; index < destinations.length; index++) {
            final int tool = index;
            context.runOnClient(minecraft -> {
               ClickGuiScreen studio = (ClickGuiScreen)minecraft.screen;
               studio.openUtility(tool);
               if (!destinations[tool].isInstance(minecraft.screen)) {
                  throw new IllegalStateException("Studio tool failed to open: " + tool);
               }
            });
            context.waitTicks(3);
            if (tool == 3) context.takeScreenshot("schizo-health-center");
            if (tool == 4) {
               context.runOnClient(minecraft -> {
                  var ui = dev.schizo.client.modules.client.UIModule.INSTANCE;
                  var before = ui.snapshotPalette();
                  var choice = ui.paletteSetting.getValue();
                  Screen themeStudio = minecraft.screen;
                  // Choose a distinct preset regardless of the currently committed choice.
                  clickButton(themeStudio, choice == UIModule.PaletteChoice.MIDNIGHT ? "Schizo" : "Midnight");
                  assertButtonActive(themeStudio, "Apply palette", true);
                  assertButtonActive(themeStudio, "Undo", true);
                  clickButton(themeStudio, "Test switch");
                  if (!before.equals(ui.snapshotPalette()) || choice != ui.paletteSetting.getValue()) {
                     throw new IllegalStateException("Theme preview mutated live settings");
                  }
                  clickButton(themeStudio, "Reload current");
                  assertCleanThemePreview(themeStudio);
                  if (!before.equals(ui.snapshotPalette()) || choice != ui.paletteSetting.getValue()) {
                     throw new IllegalStateException("Discarding preview mutated live settings");
                  }
                  clickButton(minecraft.screen, "Edit colors");
                  net.minecraft.client.gui.components.EditBox accent = null;
                  for (var child : minecraft.screen.children()) {
                     if (child instanceof net.minecraft.client.gui.components.EditBox box
                        && box.getMessage().getString().equals("Accent")) accent = box;
                  }
                  if (accent == null) throw new IllegalStateException("Custom accent input missing");
                  accent.setValue("#123");
                  boolean invalidDisabled = false;
                  for (var child : minecraft.screen.children()) {
                     if (child instanceof Button button && button.getMessage().getString().equals("Preview colors"))
                        invalidDisabled = !button.active;
                  }
                  if (!invalidDisabled) throw new IllegalStateException("Invalid hex must disable preview");
                  accent.setValue(before.accent().getRGB() == 0xffff9900 ? "#3366CCFF" : "#FF9900FF");
                  assertButtonActive(minecraft.screen, "Preview colors", true);
                  clickButton(minecraft.screen, "Preview colors");
                  if (minecraft.screen != themeStudio) {
                     throw new IllegalStateException("Custom preview did not return to its owning Theme Studio");
                  }
                  assertButtonActive(themeStudio, "Undo", true);
                  if (!before.equals(ui.snapshotPalette()) || choice != ui.paletteSetting.getValue())
                     throw new IllegalStateException("Custom preview mutated live settings");
                  clickButton(themeStudio, "Reload current");
                  assertCleanThemePreview(themeStudio);
                  if (!before.equals(ui.snapshotPalette()) || choice != ui.paletteSetting.getValue())
                     throw new IllegalStateException("Custom discard mutated live settings");
               });
               context.waitTicks(2);
               context.takeScreenshot("schizo-theme-studio");
            }
            context.runOnClient(minecraft -> {
               if (minecraft.screen instanceof dev.schizo.client.gui.screens.ClientScreen child) {
                  child.closeWithTransition();
               } else {
                  minecraft.screen.onClose();
               }
            });
            context.waitForScreen(ClickGuiScreen.class);
            context.waitTicks(3);
         }

         context.setScreen(() -> null);
         context.waitForScreen(null);
         context.waitTicks(2);
         context.runOnClient(minecraft -> {
            UIModule ui = ClientContext.getModule(UIModule.class);
            if (ui == null) {
               throw new IllegalStateException("UI module is unavailable");
            }
            if (ui.isToggled()) {
               ui.disable();
            }
         });

         context.runOnClient(minecraft -> CommandPaletteScreen.openPalette());
         context.waitForScreen(CommandPaletteScreen.class);
         context.getInput().typeChars("health");
         context.waitTicks(2);
         awaitClientScreenEntry(context);
         context.takeScreenshot("schizo-command-palette");
         context.runOnClient(minecraft -> {
            for (var child : minecraft.screen.children()) {
               if (child instanceof net.minecraft.client.gui.components.EditBox box) {
                  box.setValue("crosshair length");
                  break;
               }
            }
         });
         context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
         context.waitForScreen(dev.schizo.client.gui.screens.ModuleInspectorScreen.class);
         context.runOnClient(minecraft -> {
            var inspector = (dev.schizo.client.gui.screens.ModuleInspectorScreen)minecraft.screen;
            var target = ClientContext.getModule(dev.schizo.client.modules.render.CrosshairModule.class).getSettings().stream()
               .filter(setting -> setting.getName().equalsIgnoreCase("Length")).findFirst().orElseThrow();
            if (inspector.selectedSetting() != target)
               throw new IllegalStateException("Search did not reveal the exact registered setting");
            if (!dev.schizo.client.gui.screens.RecentSettingsScreen.wasVisited(
               ClientContext.getModule(dev.schizo.client.modules.render.CrosshairModule.class), target))
               throw new IllegalStateException("Explicit setting navigation was not recorded");
            inspector.onClose();
         });
         context.waitForScreen(CommandPaletteScreen.class);
         context.runOnClient(minecraft -> {
            boolean retained = false;
            for (var child : minecraft.screen.children()) {
               if (child instanceof net.minecraft.client.gui.components.EditBox box)
                  retained |= box.getValue().equals("crosshair length");
            }
            if (!retained) throw new IllegalStateException("Command palette lost query on return");
         });
         context.setScreen(() -> null);
         context.waitForScreen(null);

         context.setScreen(PerformanceCenterScreen::new);
         context.waitForScreen(PerformanceCenterScreen.class);
         context.waitTicks(3);
         awaitClientScreenEntry(context);
         context.takeScreenshot("schizo-performance-center");
         context.setScreen(() -> null);
         context.waitForScreen(null);

         context.setScreen(HudEditorScreen::new);
         context.waitForScreen(HudEditorScreen.class);
         context.waitTicks(3);
         awaitClientScreenEntry(context);
         context.runOnClient(minecraft -> dev.schizo.client.gui.screens.HudWorkspaceAcceptance.verify((HudEditorScreen)minecraft.screen, minecraft.getWindow()));
         context.takeScreenshot("schizo-hud-editor");
         context.setScreen(() -> null);
         context.waitForScreen(null);

         context.runOnClient(minecraft -> {
            var inventory = minecraft.player.getInventory();
            int original = inventory.getSelectedSlot();
            var selection = new TemporaryHotbarSelection();
            try {
               int temporary = (original + 1) % 9;
               selection.select(temporary);
               inventory.setSelectedSlot((original + 2) % 9);
               inventory.setSelectedSlot(temporary);
               selection.restore(true);
               if (inventory.getSelectedSlot() != temporary) {
                  throw new IllegalStateException("A stale selection owner overrode a manual slot change");
               }
            } finally {
               selection.clear();
               inventory.setSelectedSlot(original);
            }

            var stashes = ClientContext.stashRegistry;
            originalStashes.set(stashes.toJson().deepCopy());
            if (!stashes.registerEntry(new StashEntry("QA storage", 100, 200, "OVERWORLD", "singleplayer"))
               || !stashes.registerEntry(new StashEntry("QA storage", 300, 400, "OVERWORLD", "singleplayer"))) {
               throw new IllegalStateException("Distinct stashes with identical descriptions were rejected");
            }
         });

         context.setScreen(ExpeditionScreen::new);
         context.waitForScreen(ExpeditionScreen.class);
         context.waitTicks(2);
         context.takeScreenshot("schizo-expedition-discoveries");
         for (String tab : new String[]{"Travel", "Profiles", "Compatibility"}) {
            context.runOnClient(minecraft -> clickButton(minecraft.screen, tab));
            context.waitTicks(2);
            context.takeScreenshot("schizo-expedition-" + tab.toLowerCase(java.util.Locale.ROOT));
            if ("Profiles".equals(tab)) {
               context.runOnClient(minecraft -> clickButton(minecraft.screen, "Edit rules"));
               context.waitForScreen(dev.schizo.client.gui.screens.ContextProfileEditorScreen.class);
               context.waitTicks(2);
               context.runOnClient(minecraft -> {
                  var before = ClientContext.contextProfileRegistry.getRules();
                  clickButton(minecraft.screen, "New rule");
                  clickButton(minecraft.screen, "Preview save");
                  if (!(minecraft.screen instanceof dev.schizo.client.gui.screens.ContextProfileEditorScreen)
                     || !before.equals(ClientContext.contextProfileRegistry.getRules())) {
                     throw new IllegalStateException("Invalid editor draft changed the rule list");
                  }
                  clickButton(minecraft.screen, "Back");
               });
               context.waitForScreen(ExpeditionScreen.class);
               context.waitTicks(2);
            }
         }
         context.setScreen(() -> null);
         context.waitForScreen(null);

         var layoutBefore = new AtomicReference<com.google.gson.JsonObject>();
         context.runOnClient(minecraft -> {
            var layout = ClientContext.getHudEditor().exportLayoutPreset();
            layoutBefore.set(layout.deepCopy());
            var widgets = layout.getAsJsonArray("widgets");
            if (widgets.isEmpty()) {
               throw new IllegalStateException("No widgets available for preview regression");
            }

            com.google.gson.JsonObject widget = null;
            for (Object candidate : ClientContext.moduleRegistry.getRegistry()) {
               if (candidate instanceof dev.schizo.client.modules.HudWidgetModule hud
                  && hud.getRenderer() instanceof dev.schizo.client.render.ResizableHudWidgetRenderer) {
                  for (var entry : widgets) {
                     var value = entry.getAsJsonObject();
                     if (value.get("module").getAsString().equals(hud.getConfigName())) {
                        widget = value;
                        break;
                     }
                  }
               }
               if (widget != null) {
                  break;
               }
            }
            if (widget == null) {
               throw new IllegalStateException("No resizable widget available for preview regression");
            }

            widget.addProperty("scale", widget.get("scale").getAsFloat() < 1.5F ? 1.5F : 0.75F);
            minecraft.setScreen(new HudLayoutPreviewScreen(layout));
            if (layoutBefore.get().equals(ClientContext.getHudEditor().exportLayoutPreset())) {
               throw new IllegalStateException("A changed layout preview was not applied");
            }
         });
         context.waitForScreen(HudLayoutPreviewScreen.class);
         context.waitTicks(2);
         context.takeScreenshot("schizo-hud-layout-preview");
         context.setScreen(() -> null);
         context.waitForScreen(null);

         context.runOnClient(minecraft -> {
            if (!layoutBefore.get().equals(ClientContext.getHudEditor().exportLayoutPreset())) {
               throw new IllegalStateException("Cancelling a layout preview changed the original layout");
            }
            minecraft.setScreen(new HudLayoutPreviewScreen(new com.google.gson.JsonObject()));
            if (!layoutBefore.get().equals(ClientContext.getHudEditor().exportLayoutPreset())) {
               throw new IllegalStateException("Malformed preview changed the original layout");
            }
            for (var child : minecraft.screen.children()) {
               if (child instanceof Button button
                  && button.getMessage().getString().equals("Keep layout")
                  && button.active) {
                  throw new IllegalStateException("Malformed preview can be committed");
               }
            }
         });
         context.setScreen(() -> null);
         context.waitForScreen(null);
      }

      context.waitTicks(3);

      try (TestSingleplayerContext secondSingleplayer = GameTestWorlds.create(context)) {
         secondSingleplayer.getClientWorld().waitForChunksRender();
         context.waitTicks(5);

         context.runOnClient(minecraft -> {
            if (minecraft.level == null || minecraft.player == null) {
               throw new IllegalStateException("Second singleplayer world did not initialize");
            }
            if (minecraft.level == firstLevel.get()) {
               throw new IllegalStateException("Client level instance was not replaced across world recreation");
            }
            if (minecraft.player == firstPlayer.get()) {
               throw new IllegalStateException("Local player instance was not replaced across world recreation");
            }
         });

         context.setScreen(HudEditorScreen::new);
         context.waitForScreen(HudEditorScreen.class);
         context.waitTicks(3);
         awaitClientScreenEntry(context);
         context.runOnClient(minecraft -> dev.schizo.client.gui.screens.HudWorkspaceAcceptance.verify((HudEditorScreen)minecraft.screen, minecraft.getWindow()));
         context.takeScreenshot("schizo-hud-editor-reconnect");
         context.setScreen(() -> null);
         context.waitForScreen(null);
         if ("1".equals(System.getenv("SCHIZO_STABILITY_SMOKE"))) {
            verifyRepeatedClientLifecycle(context);
            TitanGuiLifecycleStress.verify(context);
         }
      }

      context.runOnClient(minecraft -> ClientContext.stashRegistry.fromJson(originalStashes.get()));

      if ("1".equals(restartPass)) {
         context.runOnClient(minecraft -> {
            var module = ClientContext.getModule(UIModule.class);
            if (!ClientContext.modulePreferencesRegistry.addFavorite(module)) {
               throw new IllegalStateException("Restart smoke already has the UI favorite");
            }
            if (module.reducedMotionSetting.getValue()) {
               throw new IllegalStateException("Restart smoke must start with reduced motion disabled");
            }
            module.reducedMotionSetting.setValue(true);
            var layout = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL;
            layout.commitDrag("CLIENT", 25, 75, 100, 100, java.util.List.of("RENDER", "CLIENT"));
            layout.setCollapsed("CLIENT", true);
            ClientContext.configurationManager.save();
         });
      }

      long failuresAfter = EventFailureTracker.GLOBAL.totalFailures();
      if (failuresAfter != failuresBefore) {
         throw new IllegalStateException(
            "Schizo event callback failures increased during GUI/world lifecycle gametest: "
               + failuresBefore + " -> " + failuresAfter
         );
      }
   }

   private static void verifyRepeatedClientLifecycle(ClientGameTestContext context) {
      int cycles = 25;
      long started = System.nanoTime();
      var module = ClientContext.getModule(dev.schizo.client.modules.render.CrosshairModule.class);
      boolean initiallyEnabled = module.isToggled();
      try {
         for (int cycle = 0; cycle < cycles; cycle++) {
            context.runOnClient(minecraft -> {
               module.setToggled(!initiallyEnabled);
               if (module.isToggled() == initiallyEnabled) {
                  throw new IllegalStateException("Crosshair toggle did not change state");
               }
            });
            context.setScreen(HudEditorScreen::new);
            context.waitForScreen(HudEditorScreen.class);
            context.waitTicks(2);
            context.setScreen(() -> null);
            context.waitForScreen(null);
            context.runOnClient(minecraft -> {
               module.setToggled(initiallyEnabled);
               if (module.isToggled() != initiallyEnabled) {
                  throw new IllegalStateException("Crosshair toggle did not restore its original state");
               }
            });
            context.waitTicks(2);
         }
      } finally {
         context.runOnClient(minecraft -> module.setToggled(initiallyEnabled));
      }
      dev.schizo.client.ClientAccess.logger.info(
         "Stability smoke completed {} HUD Editor cycles and {} Crosshair toggle pairs in {} ms",
         cycles, cycles, (System.nanoTime() - started) / 1_000_000L);
   }

   /** Exercise actual initialized-screen geometry without rewriting saved floating layout data. */
   private static void verifyFloatingScaleGeometry(ClientGameTestContext context) {
      context.runOnClient(minecraft -> {
         var ui = UIModule.INSTANCE;
         var gui = (ClickGuiScreen)minecraft.screen;
         var preferences = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL;
         var saved = preferences.toJson().deepCopy();
         float original = ui.scaleSetting.getValue();
         try {
            for (float requested : new float[]{0.1F, 0.5F, 1F, 2F}) {
               ui.scaleSetting.setValue(requested);
               gui.reflowPanelPositions();
               double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(gui.getGuiScale());
               double viewportWidth = minecraft.getWindow().getGuiScaledWidth() / scale;
               double viewportHeight = minecraft.getWindow().getGuiScaledHeight() / scale;
               if (!Double.isFinite(scale) || scale <= 0) {
                  throw new IllegalStateException("Invalid effective GUI scale for " + requested);
               }
               double searchTop = gui.panelBottom();
               for (var panel : gui.getPanels()) {
                  if (panel.getX() < 0 || panel.getY() < 0
                     || panel.getX() + panel.getWidth() > viewportWidth + 1
                     || panel.getY() + panel.getHeaderHeight() > searchTop + 1) {
                     throw new IllegalStateException("Floating header escaped viewport at scale " + requested
                        + ": " + panel.getName());
                  }
               }
               if (!saved.equals(preferences.toJson())) {
                  throw new IllegalStateException("GUI scale reflow rewrote saved floating layout");
               }
            }
         } finally {
            ui.scaleSetting.setValue(original);
            gui.reflowPanelPositions();
         }
      });
      context.waitTicks(2);
   }

   /** Resize through Fabric's supported GameTest window API; native size is diagnostic only. */
   private static void verifyFloatingWindowResize(ClientGameTestContext context) {
      int[] originalWidth = new int[1], originalHeight = new int[1];
      var originalLayout = new AtomicReference<com.google.gson.JsonElement>();
      var originalGui = new AtomicReference<ClickGuiScreen>();
      context.runOnClient(minecraft -> {
         originalWidth[0] = minecraft.getWindow().getWidth();
         originalHeight[0] = minecraft.getWindow().getHeight();
         if (originalWidth[0] <= 0 || originalHeight[0] <= 0) {
            throw new IllegalStateException("GameTest resize could not read initial game-visible dimensions");
         }
         originalGui.set((ClickGuiScreen)minecraft.screen);
         originalLayout.set(dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.toJson().deepCopy());
      });
      try {
         int[][] sizes = "1".equals(System.getenv("SCHIZO_PRISM_DISPLAY_MATRIX"))
            ? new int[][]{{640, 360}, {1024, 576}, {1280, 720}, {1920, 1080}}
            : new int[][]{{640, 360}, {1024, 576}};
         for (int[] size : sizes) {
            resizeGameTestWindow(context, size[0], size[1]);
            awaitClientScreenEntry(context);
            context.runOnClient(minecraft -> {
               if (minecraft.screen != originalGui.get()) {
                  throw new IllegalStateException("Native resize replaced the active floating GUI");
               }
               ClickGuiScreen gui = originalGui.get();
               double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(gui.getGuiScale());
               if (!Double.isFinite(scale) || scale <= 0) {
                  throw new IllegalStateException("Native resize produced invalid GUI scale");
               }
               double viewportWidth = minecraft.getWindow().getGuiScaledWidth() / scale;
               double viewportHeight = minecraft.getWindow().getGuiScaledHeight() / scale;
               double searchTop = gui.panelBottom();
               for (var panel : gui.getPanels()) {
                  if (panel.getX() < 0 || panel.getY() < 0
                     || panel.getX() + panel.getWidth() > viewportWidth + 1
                     || panel.getY() + panel.getHeaderHeight() > searchTop + 1) {
                     throw new IllegalStateException("Panel outside viewport after native resize: " + panel.getName());
                  }
               }
               if (!originalLayout.get().equals(dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.toJson())) {
                  throw new IllegalStateException("Native resize rewrote saved floating layout");
               }
            });
            context.takeScreenshot("schizo-clickgui-resize-" + size[0] + "x" + size[1]);
         }
      } finally {
         resizeGameTestWindow(context, originalWidth[0], originalHeight[0]);
         awaitClientScreenEntry(context);
      }
   }

   private static void resizeGameTestWindow(ClientGameTestContext context, int width, int height) {
      context.getInput().resizeWindow(width, height);
      var ready = new java.util.concurrent.atomic.AtomicBoolean();
      var observed = new AtomicReference<String>("not sampled");
      for (int tick = 0; tick < 60; tick++) {
         context.waitTicks(1);
         context.runOnClient(minecraft -> {
            var window = minecraft.getWindow();
            int[] actualWidth = new int[1], actualHeight = new int[1];
            int[] framebufferWidth = new int[1], framebufferHeight = new int[1];
            GLFW.glfwGetWindowSize(window.handle(), actualWidth, actualHeight);
            GLFW.glfwGetFramebufferSize(window.handle(), framebufferWidth, framebufferHeight);
            boolean screenReady = minecraft.screen instanceof ClickGuiScreen gui
               && gui.width == window.getGuiScaledWidth() && gui.height == window.getGuiScaledHeight();
            observed.set("native=" + actualWidth[0] + "x" + actualHeight[0]
               + ", native framebuffer=" + framebufferWidth[0] + "x" + framebufferHeight[0]
               + ", game=" + window.getWidth() + "x" + window.getHeight()
               + ", scaled=" + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight()
               + ", screen=" + (minecraft.screen == null ? "null" : minecraft.screen.width + "x" + minecraft.screen.height));
            ready.set(window.getWidth() == width && window.getHeight() == height && screenReady);
         });
         if (ready.get()) {
            context.runOnClient(minecraft -> dev.schizo.client.ClientAccess.logger.info(
               "GameTest resize {}x{}: {}", width, height, observed.get()));
            return;
         }
      }
      throw new IllegalStateException("GameTest resize did not reach requested game-visible geometry: "
         + width + "x" + height + "; " + observed.get());
   }

   private record ScrollProbe(
      dev.schizo.client.gui.panels.Panel panel,
      dev.schizo.client.gui.components.ModuleComponent first,
      dev.schizo.client.gui.components.ModuleComponent last) {}

   /** Exercise the same cancellation hook used for native focus loss, without requiring an OS focus switch. */
   private static void verifyKeyboardFocusCancellation(ClientGameTestContext context) {
      context.runOnClient(minecraft -> {
         var gui = (ClickGuiScreen)minecraft.screen;
         var tab = new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_TAB, 0, 0);
         gui.keyPressed(tab);
         gui.keyReleased(tab);
         dev.schizo.client.gui.components.ModuleComponent focused = null;
         for (var panel : gui.getPanels()) {
            for (var child : panel.getRegistry()) {
               if (child instanceof dev.schizo.client.gui.components.ModuleComponent row
                  && gui.isKeyboardFocused(row)) focused = row;
            }
         }
         if (focused == null) throw new IllegalStateException("Tab did not establish module keyboard ownership");
         try {
            var cancel = ClickGuiScreen.class.getDeclaredMethod("cancelTransientInput");
            cancel.setAccessible(true);
            cancel.invoke(gui);
            if (gui.isKeyboardFocused(focused)) {
               throw new IllegalStateException("Transient input cancellation retained module keyboard ownership");
            }
            gui.keyPressed(tab);
            gui.keyReleased(tab);
            boolean reacquired = false;
            for (var panel : gui.getPanels()) {
               for (var child : panel.getRegistry()) {
                  if (child instanceof dev.schizo.client.gui.components.ModuleComponent row
                     && gui.isKeyboardFocused(row)) reacquired = true;
               }
            }
            if (!reacquired) throw new IllegalStateException("Tab failed to reacquire focus after cancellation");
            cancel.invoke(gui);
         } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not exercise the transient input cancellation hook", failure);
         }
      });
   }

   /** Prove clipped rows remain reachable by wheel input and the keyboard reveal path. */
   private static void verifyFloatingScrollReachability(ClientGameTestContext context) {
      var probe = new AtomicReference<ScrollProbe>();
      var originalLayout = new AtomicReference<com.google.gson.JsonElement>();
      context.runOnClient(minecraft -> {
         var gui = (ClickGuiScreen)minecraft.screen;
         originalLayout.set(dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.toJson().deepCopy());
         int largestOverflow = 0;
         for (var panel : gui.getPanels()) {
            if (!(panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel) || !panel.isExpanded()) continue;
            panel.resetScroll();
            dev.schizo.client.gui.components.ModuleComponent first = null, last = null;
            for (var child : panel.getRegistry()) {
               if (child instanceof dev.schizo.client.gui.components.ModuleComponent row && panel.canFocusModule(row)) {
                  if (first == null) first = row;
                  last = row;
               }
            }
            if (first == null || last == null) continue;
            int body = panel.getHeight() - panel.getHeaderHeight();
            int overflow = last.getYOffset() + last.getBaseHeight() - panel.getHeight();
            if (body >= Math.max(first.getBaseHeight(), last.getBaseHeight()) && overflow > largestOverflow) {
               largestOverflow = overflow;
               probe.set(new ScrollProbe(panel, first, last));
            }
         }
         if (probe.get() == null) throw new IllegalStateException("Scroll test did not find an overflowing category");
      });
      try {
         context.runOnClient(minecraft -> scrollProbe((ClickGuiScreen)minecraft.screen, probe.get(), -10000));
         awaitScrollRow(context, probe, false);
         context.takeScreenshot("schizo-clickgui-scroll-bottom");
         context.runOnClient(minecraft -> scrollProbe((ClickGuiScreen)minecraft.screen, probe.get(), 10000));
         awaitScrollRow(context, probe, true);
         context.runOnClient(minecraft -> {
            ScrollProbe p = probe.get();
            p.panel().revealModuleHeader(p.last());
            if (!scrollRowVisible(p, false)) throw new IllegalStateException("Keyboard reveal could not expose final row");
            p.panel().revealModuleHeader(p.first());
            if (!scrollRowVisible(p, true)) throw new IllegalStateException("Keyboard reveal could not expose first row");
            if (!originalLayout.get().equals(dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.toJson())) {
               throw new IllegalStateException("Scrolling or keyboard reveal rewrote saved floating layout");
            }
         });
      } finally {
         context.runOnClient(minecraft -> probe.get().panel().resetScroll());
      }
      context.waitTicks(2);
   }

   private static void scrollProbe(ClickGuiScreen gui, ScrollProbe p, double amount) {
      var panel = p.panel();
      double scale = dev.schizo.client.render.GuiScaleUtils.calculateScaleMultiplier(gui.getGuiScale());
      double x = (panel.getX() + panel.getWidth() / 2.0) * scale;
      double y = (panel.getY() + panel.getHeaderHeight() + 2.0) * scale;
      if (!gui.mouseScrolled(x, y, 0, amount)) throw new IllegalStateException("Category did not consume wheel input");
   }

   private static boolean scrollRowVisible(ScrollProbe p, boolean first) {
      var panel = p.panel();
      var row = first ? p.first() : p.last();
      int top = row.getYOffset();
      if (top < panel.getHeaderHeight() || top + row.getBaseHeight() > panel.getVisibleHeight()) return false;
      double x = panel.getX() + panel.getWidth() / 2.0;
      double y = panel.getY() + top + row.getBaseHeight() / 2.0;
      return panel.findVisibleModuleAt(x, y) == row;
   }

   private static void awaitScrollRow(ClientGameTestContext context, AtomicReference<ScrollProbe> probe, boolean first) {
      var visible = new java.util.concurrent.atomic.AtomicBoolean();
      for (int tick = 0; tick < 100; tick++) {
         context.waitTicks(1);
         context.runOnClient(minecraft -> visible.set(scrollRowVisible(probe.get(), first)));
         if (visible.get()) return;
      }
      throw new IllegalStateException("Scroll did not reveal " + (first ? "first" : "last") + " module row");
   }

   private record FontState(boolean enabled, int size,
                            dev.schizo.client.settings.options.FontsStyleChoice style) {}

   private static void verifyFontLifecycle(ClientGameTestContext context) {
      var original = new AtomicReference<FontState>();
      var active = new AtomicReference<dev.schizo.client.render.AtlasTextRenderer>();
      var fonts = dev.schizo.client.modules.client.FontsModule.INSTANCE;
      var renderer = dev.schizo.client.render.FontRenderer.INSTANCE;
      context.runOnClient(minecraft -> {
         original.set(new FontState(fonts.isToggled(), fonts.sizeSetting.getValue(), fonts.styleSetting.getValue()));
         if (!fonts.isToggled()) fonts.setToggled(true);
      });
      try {
         context.waitTicks(5);
         context.runOnClient(minecraft -> {
            active.set(renderer.getRenderer());
            PrismFontAcceptance.verifyCustomMetrics(renderer);
            if (!renderer.reloadIfNeeded() || renderer.getRenderer() != active.get())
               throw new IllegalStateException("Identical font configuration recreated the atlas");
         });
         context.runOnClient(minecraft -> fonts.sizeSetting.setValue(original.get().size() == 20 ? 12 : 20));
         awaitFontReplacement(context, active);
         context.takeScreenshot("schizo-font-size");
         context.runOnClient(minecraft -> fonts.styleSetting.setValue(
            original.get().style() == dev.schizo.client.settings.options.FontsStyleChoice.BOLD
               ? dev.schizo.client.settings.options.FontsStyleChoice.PLAIN
               : dev.schizo.client.settings.options.FontsStyleChoice.BOLD));
         awaitFontReplacement(context, active);
         context.takeScreenshot("schizo-font-style");
         context.runOnClient(minecraft -> {
            fonts.setToggled(false);
            fonts.sizeSetting.setValue(original.get().size());
            fonts.styleSetting.setValue(original.get().style());
         });
         context.waitTicks(6);
         context.runOnClient(minecraft -> {
            if (renderer.getRenderer() != active.get())
               throw new IllegalStateException("Disabled fonts replaced the active atlas");
            if (renderer.getWidth("Font lifecycle sample") != minecraft.font.width("Font lifecycle sample"))
               throw new IllegalStateException("Disabled fonts did not use vanilla metrics");
            PrismFontAcceptance.verifyVanillaMetrics(renderer, minecraft.font);
         });
         context.takeScreenshot("schizo-font-vanilla");
         context.runOnClient(minecraft -> fonts.setToggled(true));
         awaitFontReplacement(context, active);
         context.takeScreenshot("schizo-font-restored");
         verifyFontAfterResourceReload(context, active.get());
      } finally {
         context.runOnClient(minecraft -> {
            var state = original.get();
            fonts.sizeSetting.setValue(state.size());
            fonts.styleSetting.setValue(state.style());
            fonts.setToggled(state.enabled());
         });
      }
   }

   private static void verifyFontAfterResourceReload(ClientGameTestContext context,
         dev.schizo.client.render.AtlasTextRenderer expected) {
      var reload = new AtomicReference<java.util.concurrent.CompletableFuture<Void>>();
      context.runOnClient(minecraft -> reload.set(minecraft.reloadResourcePacks()));
      for (int tick = 0; tick < 300 && !reload.get().isDone(); tick++) {
         context.waitTicks(1);
      }
      if (!reload.get().isDone()) {
         throw new IllegalStateException("Client resource reload did not finish");
      }
      reload.get().join();
      var overlayDismissed = new java.util.concurrent.atomic.AtomicBoolean();
      for (int tick = 0; tick < 300 && !overlayDismissed.get(); tick++) {
         context.waitTicks(1);
         context.runOnClient(minecraft -> overlayDismissed.set(minecraft.getOverlay() == null));
      }
      if (!overlayDismissed.get()) {
         throw new IllegalStateException("Resource loading overlay did not dismiss");
      }
      context.waitForScreen(ClickGuiScreen.class);
      awaitClientScreenEntry(context);
      context.waitTicks(2);
      context.runOnClient(minecraft -> {
         var renderer = dev.schizo.client.render.FontRenderer.INSTANCE;
         if (!renderer.reloadIfNeeded() || renderer.getRenderer() != expected) {
            throw new IllegalStateException("Resource reload displaced the active custom font");
         }
         PrismFontAcceptance.verifyCustomMetrics(renderer);
         dev.schizo.client.ClientAccess.logger.info("PRISM font lifecycle and decoded glyph measurements verified after resource reload.");
      });
      context.takeScreenshot("schizo-font-resource-reload");
      if ("1".equals(System.getenv("SCHIZO_FONT_DIAGNOSTIC"))) {
         for (int frame = 0; frame < 8; frame++) {
            context.waitTicks(2);
            context.takeScreenshot("schizo-font-diagnostic-" + frame);
         }
      }
   }

   private static void awaitFontReplacement(ClientGameTestContext context,
         AtomicReference<dev.schizo.client.render.AtlasTextRenderer> previous) {
      var next = new AtomicReference<dev.schizo.client.render.AtlasTextRenderer>();
      for (int tick = 0; tick < 60; tick++) {
         context.waitTicks(1);
         context.runOnClient(minecraft -> {
            var current = dev.schizo.client.render.FontRenderer.INSTANCE.getRenderer();
            if (current != previous.get()) {
               if (current.getWidth("Font lifecycle sample") <= 0 || current.getHeight() <= 0)
                  throw new IllegalStateException("Replacement font has invalid metrics");
               next.set(current);
            }
         });
         if (next.get() != null) {
            previous.set(next.get());
            context.waitTicks(2);
            return;
         }
      }
      throw new IllegalStateException("Font atlas replacement did not converge");
   }

   private static void awaitClientScreenEntry(ClientGameTestContext context) {
      var settled = new java.util.concurrent.atomic.AtomicBoolean();
      for (int tick = 0; tick < 40; tick++) {
         context.runOnClient(minecraft -> settled.set(
            minecraft.screen instanceof dev.schizo.client.gui.screens.ClientScreen screen
               && !screen.isClosing() && screen.getTransitionOpacity() >= 1.0F));
         if (settled.get()) return;
         context.waitTicks(1);
      }
      throw new IllegalStateException("Client screen entry transition did not settle");
   }

   private static void assertButtonActive(Screen screen, String label, boolean expected) {
      for (var child : screen.children()) {
         if (child instanceof Button button && button.getMessage().getString().equals(label)) {
            if (!button.visible || button.active != expected) {
               throw new IllegalStateException("Unexpected button state: " + label + ", expected active=" + expected);
            }
            return;
         }
      }
      throw new IllegalStateException("Missing button: " + label + " on " + screen.getClass().getSimpleName());
   }

   private static void assertCleanThemePreview(Screen screen) {
      assertButtonActive(screen, "Apply palette", false);
      assertButtonActive(screen, "Undo", false);
      assertButtonActive(screen, "Redo", false);
   }

   private static void clickButton(Screen screen, String label) {
      for (var child : screen.children()) {
         if (child instanceof Button button && button.getMessage().getString().equals(label)) {
            var event = new MouseButtonEvent(
               button.getX() + 2,
               button.getY() + 2,
               new MouseButtonInfo(0, 0)
            );
            if (!screen.mouseClicked(event, false)) {
               throw new IllegalStateException("Button ignored click: " + label);
            }
            screen.mouseReleased(event);
            return;
         }
      }
      throw new IllegalStateException("Missing button: " + label + " on " + screen.getClass().getSimpleName()
         + "; available buttons: " + screen.children().stream()
            .filter(Button.class::isInstance).map(Button.class::cast)
            .map(button -> button.getMessage().getString()).toList());
   }

   private static void verifyScissorOwnership() {
      var state = com.mojang.blaze3d.systems.RenderSystem.getScissorStateForRenderTypeDraws();
      boolean enabled = state.enabled();
      int x = state.x(), y = state.y(), width = state.width(), height = state.height();
      try {
         state.enable(7, 9, 31, 37);
         dev.schizo.client.gui.ScissorStack.push(0, 0, 16, 16);
         try {
            int innerX = state.x(), innerY = state.y(), innerW = state.width(), innerH = state.height();
            dev.schizo.client.gui.ScissorStack.pushIntersection(4, 4, 4, 4);
            try {
               if (!state.enabled() || state.width() > innerW || state.height() > innerH) {
                  throw new IllegalStateException("Nested scissor escaped parent");
               }
            } finally {
               dev.schizo.client.gui.ScissorStack.pop();
            }
            if (!state.enabled() || state.x() != innerX || state.y() != innerY
               || state.width() != innerW || state.height() != innerH) {
               throw new IllegalStateException("Nested scissor did not restore its predecessor");
            }
         } finally {
            dev.schizo.client.gui.ScissorStack.pop();
         }
         if (!state.enabled() || state.x() != 7 || state.y() != 9
            || state.width() != 31 || state.height() != 37) {
            throw new IllegalStateException("Schizo scissor did not restore external clipping");
         }
      } finally {
         if (enabled) state.enable(x, y, width, height);
         else state.disable();
      }
   }

}
