/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

/** Pure, guarded resize-scale calculation for HUD widgets. */
public final class HudWidgetResize {
   private static final float MIN_SCALE = 0.5F;
   private static final float MAX_SCALE = 2.0F;

   private HudWidgetResize() {
   }

   /**
    * Calculates a resize scale from the pointer position. Invalid or degenerate inputs leave
    * the current scale unchanged rather than allowing NaN or infinity into a numeric setting.
    */
   public static float calculateScale(
      double mouseX,
      double mouseY,
      double widgetX,
      double widgetY,
      double contentWidth,
      double contentHeight,
      float currentScale
   ) {
      return calculateScale(mouseX, mouseY, widgetX, widgetY, contentWidth, contentHeight, currentScale, 1.0);
   }

   /**
    * Converts pointer coordinates into the widget's own size setting, excluding the
    * additional global HUD scale applied during rendering.
    */
   public static float calculateScale(
      double mouseX,
      double mouseY,
      double widgetX,
      double widgetY,
      double contentWidth,
      double contentHeight,
      float currentScale,
      double hudScaleMultiplier
   ) {
      float fallback = Float.isFinite(currentScale)
         ? clamp(currentScale)
         : 1.0F;
      if (!Double.isFinite(mouseX)
         || !Double.isFinite(mouseY)
         || !Double.isFinite(widgetX)
         || !Double.isFinite(widgetY)
         || !Double.isFinite(contentWidth)
         || !Double.isFinite(contentHeight)
         || contentWidth <= 0.0
         || contentHeight <= 0.0
         || !Double.isFinite(hudScaleMultiplier)
         || hudScaleMultiplier <= 0.0) {
         return fallback;
      }

      double effectiveWidth = contentWidth * hudScaleMultiplier;
      double effectiveHeight = contentHeight * hudScaleMultiplier;
      if (!Double.isFinite(effectiveWidth) || !Double.isFinite(effectiveHeight)
         || effectiveWidth <= 0.0 || effectiveHeight <= 0.0) {
         return fallback;
      }

      double scale = Math.min(
         (mouseX - widgetX) / effectiveWidth,
         (mouseY - widgetY) / effectiveHeight
      );
      if (!Double.isFinite(scale)) {
         return fallback;
      }

      double rounded = Math.floor(scale * 100.0) / 100.0;
      if (!Double.isFinite(rounded)) {
         return fallback;
      }
      return clamp((float)rounded);
   }

   /** A constant GUI-space handle, bounded by the actual widget dimensions. */
   public static float handleExtent(float width, float height) {
      if (!Float.isFinite(width) || !Float.isFinite(height)) return 0F;
      return Math.max(0F, Math.min(5F, Math.min(width, height)));
   }

   public static boolean handleContains(double x, double y, float left, float top, float width, float height) {
      float extent = handleExtent(width, height);
      double right = (double)left + width, bottom = (double)top + height;
      return extent > 0F && Double.isFinite(x) && Double.isFinite(y)
         && Float.isFinite(left) && Float.isFinite(top)
         && x >= right - extent && x <= right && y >= bottom - extent && y <= bottom;
   }

   /** Capture the pointer's actual grab position and the original content geometry. */
   public record Gesture(double pointerX, double pointerY, double contentWidth,
                         double contentHeight, double hudScale, float initialScale) {
      public boolean valid() {
         return Double.isFinite(pointerX) && Double.isFinite(pointerY)
            && Double.isFinite(contentWidth) && contentWidth > 0D
            && Double.isFinite(contentHeight) && contentHeight > 0D
            && Double.isFinite(hudScale) && hudScale > 0D
            && Double.isFinite(contentWidth * hudScale) && contentWidth * hudScale > 0D
            && Double.isFinite(contentHeight * hudScale) && contentHeight * hudScale > 0D
            && Float.isFinite(initialScale) && initialScale >= MIN_SCALE && initialScale <= MAX_SCALE;
      }

      public float scaleAt(double x, double y, float currentScale) {
         float fallback = Float.isFinite(currentScale) ? clamp(currentScale) : 1F;
         if (!valid() || !Double.isFinite(x) || !Double.isFinite(y)) return fallback;
         double dx = x - pointerX, dy = y - pointerY;
         if (!Double.isFinite(dx) || !Double.isFinite(dy)) return fallback;
         if (dx == 0D && dy == 0D) return initialScale;
         double scale = initialScale + Math.min(dx / (contentWidth * hudScale),
            dy / (contentHeight * hudScale));
         if (!Double.isFinite(scale)) return fallback;
         // Round relative gestures to the nearest percentage to avoid a
         // downward bias and preserve exact whole-percent starting scales.
         return (float)(Math.round(Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale)) * 100D) / 100D);
      }
   }

   /** Adjust the widget's own scale in whole percentage points, independent of global HUD scale. */
   public static float adjustPercent(float currentScale, int points) {
      if (!Float.isFinite(currentScale)) return 1.0F;
      long percent = Math.round(clamp(currentScale) * 100.0F);
      return Math.max(50L, Math.min(200L, percent + (long)points)) / 100.0F;
   }

   private static float clamp(float scale) {
      return Math.max(MIN_SCALE, Math.min(scale, MAX_SCALE));
   }
}
