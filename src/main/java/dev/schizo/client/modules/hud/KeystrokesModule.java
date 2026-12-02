package dev.schizo.client.modules.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.gui.UiMotionPolicy;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.ResizableHudWidgetRenderer;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.ColorSetting;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.utils.FloatAnimation;
import java.awt.Color;
import dev.schizo.mixin.KeyMappingAccessor;
import net.minecraft.locale.Language;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.network.chat.Component;

/**
 * Local movement-key display inspired by BlackOut Keys (KassuK and OLEPOSSU).
 * Uses Schizo's own widget, color, input and monotonic animation systems.
 */
public final class KeystrokesModule extends HudWidgetModule {
   private static final String[] PREVIEW = {"W","A","S","D","SPACE","LMB","RMB"};
   private final FloatAnimation[] animations = new FloatAnimation[7];
   private final HudTextWidthCache[] widths = new HudTextWidthCache[7];
   private final KeystrokesLabelCache<KeyMapping>[] labels;
   private final HudListWork.LabelCache<Component>[] displayLabels;
   private final KeyMapping[] bindings = new KeyMapping[7];
   private final Setting<Boolean> jump;
   private final Setting<Boolean> mouse;
   private final Setting<Boolean> theme;
   private final Setting<Color> idleColor;
   private final Setting<Color> pressedColor;
   private final Setting<Integer> fade;
   private boolean wasInteractive;

   @SuppressWarnings("unchecked")
   public KeystrokesModule() {
      super("Keystrokes", "keys", "wasd");
      this.labels = (KeystrokesLabelCache<KeyMapping>[]) new KeystrokesLabelCache<?>[7];
      this.displayLabels = (HudListWork.LabelCache<Component>[]) new HudListWork.LabelCache<?>[7];
      this.jump = this.add(new BooleanSetting("Jump", true));
      this.mouse = this.add(new BooleanSetting("Mouse", true));
      this.theme = this.add(new BooleanSetting("ThemeColor", true));
      this.idleColor = this.add(new ColorSetting("Background", new Color(12, 12, 12, 220)));
      this.pressedColor = this.add(new ColorSetting("Pressed", new Color(168, 85, 247, 235),
         ignored -> !this.theme.getValue()));
      this.fade = this.add(new NumberSetting<>("Fade", 180, 0, 1000));
      for (int i = 0; i < this.animations.length; i++) {
         this.animations[i] = new FloatAnimation();
         this.widths[i] = new HudTextWidthCache();
         this.displayLabels[i] = new HudListWork.LabelCache<>(Component::literal);
         this.labels[i] = new KeystrokesLabelCache<>(binding -> binding.getTranslatedKeyMessage().getString(), PREVIEW[i]);
      }
      var widget = new ResizableHudWidgetRenderer(this);
      widget.enableResizing(this);
      this.setRenderer(widget);
   }

   @Override
   public float[] calculateDimensions() {
      return this.dimensions(KeystrokesGeometry.WIDTH,
         KeystrokesGeometry.height(this.jump.getValue(), this.mouse.getValue()));
   }

   @Override public void onEnable() { this.reset(); }
   @Override public void onDisable() { this.reset(); }

   private void reset() {
      for (var animation : this.animations) animation.setValue(0F);
      this.wasInteractive = false;
   }

   @Override
   public void renderContent(PoseStack poses) {
      var mc = ClientAccess.schizoMinecraft;
      var options = mc.options;
      this.bindings[0] = options.keyUp;
      this.bindings[1] = options.keyLeft;
      this.bindings[2] = options.keyDown;
      this.bindings[3] = options.keyRight;
      this.bindings[4] = options.keyJump;
      this.bindings[5] = options.keyAttack;
      this.bindings[6] = options.keyUse;
      boolean interactive = mc.player != null && mc.screen == null && mc.isWindowActive() && this.isToggled();
      if (!interactive && this.wasInteractive) this.reset();
      this.wasInteractive = interactive;
      boolean showJump = this.jump.getValue(), showMouse = this.mouse.getValue();
      var ui = UIModule.INSTANCE;
      long duration = UiMotionPolicy.durationMillis(this.fade.getValue(), ui == null ? 1F : ui.getAnimationSpeed());
      Color idle = this.idleColor.getValue();
      Color active = this.theme.getValue() ? this.getHudColor(this.getRenderer().getY()) : this.pressedColor.getValue();

      // Submit all key backgrounds together, before the text pass.
      for (int i = 0; i < 7; i++) {
         if (!KeystrokesGeometry.visible(i, showJump, showMouse)) {
            this.animations[i].setValue(0F);
            continue;
         }
         if (!interactive) this.animations[i].setValue(0F);
         else this.animations[i].setTarget(this.bindings[i].isDown(), duration);
         int x = KeystrokesGeometry.x(i), y = KeystrokesGeometry.y(i, showJump);
         GuiDrawUtils.fillRect(poses, x, y, x + KeystrokesGeometry.width(i),
            y + KeystrokesGeometry.CELL, ColorUtils.blendArgb(active, idle, this.animations[i].getValue()));
      }
      GuiDrawUtils.flush();

      var font = FontRenderer.INSTANCE;
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      Object language = Language.getInstance();
      long now = System.nanoTime();
      float fontHeight = font.getHeight();
      for (int i = 0; i < 7; i++) {
         if (!KeystrokesGeometry.visible(i, showJump, showMouse)) continue;
         KeyMapping binding = this.bindings[i];
         String text = this.labels[i].resolve(binding, ((KeyMappingAccessor)binding).getKey(), language, now);
         Component display = this.displayLabels[i].get(text);
         float width = this.widths[i].measure(text, identity, font::getWidth);
         float scale = Math.min(1F, (KeystrokesGeometry.width(i) - 4F) / Math.max(1F, width));
         float x = KeystrokesGeometry.x(i) + (KeystrokesGeometry.width(i) - width * scale) / 2F;
         float y = KeystrokesGeometry.y(i, showJump) + (KeystrokesGeometry.CELL - fontHeight * scale) / 2F;
         if (scale == 1F) {
            font.drawWithoutShadow(poses, display, x, y, 0xFFF2F3F6, DisplayMode.NORMAL);
            continue;
         }
         poses.pushPose();
         try {
            poses.translate(x, y, 0F);
            poses.scale(scale, scale, 1F);
            font.drawWithoutShadow(poses, display, 0F, 0F, 0xFFF2F3F6, DisplayMode.NORMAL);
         } finally {
            poses.popPose();
         }
      }
      GuiDrawUtils.flush();
   }
}
