package dev.schizo.client.modules.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.render.ClientEmblem;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.ResizableHudWidgetRenderer;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.StringSetting;
import dev.schizo.client.settings.options.HudAnchor;
import java.awt.Color;

/** Visual identity uses the client emblem, not a hardcoded name. */
public class WatermarkModule extends HudWidgetModule {
   private static final int EMBLEM_HEIGHT = 28;
   public final Setting<Boolean> versionColorSetting;
   private final Setting<String> textSetting;
   private final HudTextWidthCache customWidth = new HudTextWidthCache();
   private final HudTextWidthCache versionWidth = new HudTextWidthCache();

   public String getVersionText() {
      return "v" + ClientAccess.getVersion();
   }

   private String customText() {
      String configured = this.textSetting.getValue().strip();
      // Existing default text is migrated visually without overwriting user settings.
      return configured.equalsIgnoreCase("Schizo") ? "" : configured;
   }

   @Override
   public float[] calculateDimensions() {
      FontRenderer font = FontRenderer.INSTANCE;
      String custom = this.customText();
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      float width = ClientEmblem.widthForHeight(EMBLEM_HEIGHT) + 4
         + this.versionWidth.measure(this.getVersionText(), identity, font::getWidth);
      if (!custom.isEmpty()) width += this.customWidth.measure(custom, identity, font::getWidth) + 3;
      else this.customWidth.clear();
      return this.dimensions(width, Math.max(EMBLEM_HEIGHT, font.getHeight()));
   }

   @Override
   public void renderContent(PoseStack poses) {
      ClientEmblem.draw(poses, 0, 0, EMBLEM_HEIGHT, ClientEmblem.PRIMARY);
      GuiDrawUtils.flush();
      FontRenderer font = FontRenderer.INSTANCE;
      float x = ClientEmblem.widthForHeight(EMBLEM_HEIGHT) + 4;
      float y = (EMBLEM_HEIGHT - font.getHeight()) / 2.0F;
      String custom = this.customText();
      Color theme = this.getHudColor(this.getRenderer().getY());
      if (!custom.isEmpty()) {
         font.drawWithShadow(poses, custom, x, y, theme);
         Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
         x += this.customWidth.measure(custom, identity, font::getWidth) + 3;
      }
      font.drawWithShadow(poses, this.getVersionText(), x, y,
         this.versionColorSetting.getValue() ? Color.WHITE : theme);
   }

   public WatermarkModule() {
      super("Watermark", new String[0]);
      this.versionColorSetting = this.add(new BooleanSetting("VersionColor", true));
      this.textSetting = this.add(new StringSetting("Text", ""));
      ResizableHudWidgetRenderer renderer = new ResizableHudWidgetRenderer(this);
      renderer.enableHudScale();
      renderer.enableResizing(this);
      this.setRenderer(renderer);
      this.getRenderer().setAnchor(HudAnchor.TOP_LEFT);
      this.setToggled(true);
   }
}
