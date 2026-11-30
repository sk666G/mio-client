/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.utils.InterpolatedFloat;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.util.Mth;

public class HudTextRow {
   private final Supplier<? extends Component> textSupplier;
   private final Supplier<?> visibilitySupplier;
   private final FloatAnimation visibilityAnimation = new FloatAnimation();
   private final HudTextWidthCache widthCache = new HudTextWidthCache();
   private float visibility;
   private Component cachedText;
   private float measuredTextWidth;
   public final InterpolatedFloat widthAnimation;

   public void updateVisibility() {
      boolean drawn = this.isDrawn();
      this.visibilityAnimation.setTarget(drawn, 250L);
      this.visibility = this.visibilityAnimation.getValue();
      if (this.visibility > 0.0F) {
         this.cachedText = this.textSupplier.get();
      } else {
         this.widthAnimation.setValue(0.0F);
         this.measuredTextWidth = 0.0F;
         this.widthCache.clear();
      }
   }

   public HudTextRow(Supplier<? extends Component> textSupplier, Supplier<?> visibilitySupplier) {
      this.cachedText = Component.empty();
      this.widthAnimation = new InterpolatedFloat(2.0F, true);
      this.textSupplier = textSupplier;
      this.visibilitySupplier = visibilitySupplier;
   }

   public boolean isDrawn() {
      Boolean visible = (Boolean)this.visibilitySupplier.get();
      return visible;
   }

   public void renderRow(
      PoseStack poses, float x, float y, Color color, boolean shadow
   ) {
      if (this.visibility == 0.0F) {
         InterpolatedFloat animationForReset = this.widthAnimation;
         resetWidth(animationForReset);
      } else {
         FontRenderer font = FontRenderer.INSTANCE;
         float textWidth = this.measuredTextWidth;
         HUDModule hudSettings = MixinModuleRegistry.gameHud;
         Setting<Boolean> smoothWidthOption = hudSettings.smoothWidthSetting;
         Boolean smoothWidth = smoothWidthOption.getValue();
         if (smoothWidth) {
            this.widthAnimation.setTarget(textWidth);
         } else {
            this.widthAnimation.setValue(textWidth);
         }
         if (this.visibility > 0.0F) {
            double originalAlpha = color.getAlpha();
            float visibilityForAlpha = this.visibility;
            double scaledVisibility = visibilityForAlpha * 2.0F;
            int packedColor = ColorUtils.toArgb(
               color, (int)(originalAlpha * Mth.clamp(scaledVisibility, 0.1D, 1.0D))
            );
            font = FontRenderer.INSTANCE;
            if (shadow) {
               font.drawWithShadow(poses, this.getText(), x, y, packedColor);
            } else {
               font.drawWithoutShadow(poses, this.getText(), x, y, packedColor, DisplayMode.NORMAL);
            }
         }
      }
   }

   private static void resetWidth(InterpolatedFloat animation) {
      animation.setValue(0.0F);
   }

   public Component getText() {
      return this.cachedText;
   }

   public float measureTextWidth(FontRenderer font) {
      this.measuredTextWidth = this.widthCache.measure(this.cachedText.getString(), font.measurementIdentity(), font::getWidth);
      return this.measuredTextWidth;
   }

   public float getVisibility() {
      return this.visibility;
   }

}
