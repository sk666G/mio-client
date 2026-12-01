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
import dev.schizo.client.utils.InterpolatedFloat;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.UiMotionPolicy;
import dev.schizo.client.modules.client.UIModule;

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
   private boolean visibilityTarget;
   private float visibility;
   private float easedVisibility;
   private Component cachedText;
   private float measuredTextWidth;
   private float sortWidth;
   public final InterpolatedFloat widthAnimation;

   public void updateVisibility() {
      boolean drawn = this.isDrawn();
      if (drawn != this.visibilityTarget) {
         UIModule ui = UIModule.INSTANCE;
         this.visibilityAnimation.setTarget(drawn, UiMotionPolicy.durationMillis(250L, ui == null ? 1F : ui.getAnimationSpeed()));
         this.visibilityTarget = drawn;
      }
      float previous = this.visibility;
      this.visibility = this.visibilityAnimation.getValue();
      if (this.visibility != previous) this.easedVisibility = easeVisibility(this.visibility);
      if (this.visibility > 0.0F) {
         this.cachedText = this.textSupplier.get();
      } else if (previous > 0F || this.measuredTextWidth != 0F
         || this.widthAnimation.currentValue != 0F || this.widthAnimation.targetValue != 0F
         || this.widthAnimation.previousValue != 0F) {
         this.widthAnimation.setValue(0.0F);
         this.measuredTextWidth = 0.0F;
         this.widthCache.clear();
      }
   }

   public HudTextRow(Supplier<? extends Component> textSupplier, Supplier<?> visibilitySupplier) {
      this.cachedText = Component.empty();
      this.widthAnimation = new InterpolatedFloat(() -> UIModule.INSTANCE == null ? 1F : UIModule.INSTANCE.getAnimationSpeed(), true, 140L);
      this.textSupplier = textSupplier;
      this.visibilitySupplier = visibilitySupplier;
   }

   public boolean isDrawn() {
      Boolean visible = (Boolean)this.visibilitySupplier.get();
      return visible;
   }

   static float easeVisibility(float visibility) {
      if (!Float.isFinite(visibility) || visibility <= 0F) return 0F;
      if (visibility >= 1F) return 1F;
      double inverse = 1.0F - visibility;
      double square = inverse * inverse;
      return (float)(1D - square * square);
   }

   float getEasedVisibility() { return this.easedVisibility; }

   /** The inter-row gap must collapse with the row to avoid a one-pixel jump. */
   static float rowAdvance(int rowHeight, float easedVisibility) {
      return (Math.max(0, rowHeight) + 1F) *
         (Float.isFinite(easedVisibility) ? Math.clamp(easedVisibility, 0F, 1F) : 0F);
   }

   /** Set the current width target before alignment samples the animation. */
   float prepareRenderWidth(boolean smoothWidth) {
      if (this.visibility <= 0F || !smoothWidth) {
         float width = this.visibility <= 0F ? 0F : this.measuredTextWidth;
         this.widthAnimation.setValue(width);
         return width;
      }
      this.widthAnimation.setTarget(this.measuredTextWidth);
      return this.widthAnimation.updateAndGet();
   }

   public void renderRow(PoseStack poses, float x, float y, Color color, boolean shadow) {
      if (this.visibility <= 0F) return;
      int packedColor = ColorUtils.toArgb(color,
         (int)(color.getAlpha() * Mth.clamp(this.visibility * 2.0F, 0.1D, 1.0D)));
      FontRenderer font = FontRenderer.INSTANCE;
      if (shadow) font.drawWithShadow(poses, this.getText(), x, y, packedColor);
      else font.drawWithoutShadow(poses, this.getText(), x, y, packedColor, DisplayMode.NORMAL);
   }

   public Component getText() {
      return this.cachedText;
   }

   public float measureTextWidth(FontRenderer font) {
      return this.measureTextWidth(font, font.isCustomRendererAvailable() ? font.measurementIdentity() : null);
   }

   float measureTextWidth(FontRenderer font, Object identity) {
      this.measuredTextWidth = this.widthCache.measure(this.cachedText.getString(), identity, font::getWidth);
      return this.measuredTextWidth;
   }

   void refreshSortWidth(FontRenderer font, Object identity) {
      // Both consumers measure the same live display string. Keep their sampled
      // results separate, but share the stable-font measurement itself.
      this.refreshSortWidth(this.cachedText.getString(), font, identity);
   }

   /** Module-list sorting supplies its live label even before the next render sample. */
   void refreshSortWidth(String label, FontRenderer font, Object identity) {
      this.sortWidth = this.widthCache.measure(label, identity, font::getWidth);
   }

   float sortWidth() { return this.sortWidth; }

   public float getVisibility() {
      return this.visibility;
   }

}
