/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

/** Shared viewport-safe positioning for HUD widgets. */
public final class HudWidgetPosition {
   private HudWidgetPosition() {
   }

   /**
    * Clamps an absolute widget coordinate so its extent remains inside the viewport.
    * Oversized widgets are pinned to the leading edge because no fully visible position exists.
    */
   public static float clampToViewport(float position, float viewportSize, float widgetSize) {
      if (!Float.isFinite(viewportSize) || viewportSize <= 0.0F) {
         return 0.0F;
      }

      float safeWidgetSize = Float.isFinite(widgetSize) ? Math.max(0.0F, widgetSize) : viewportSize;
      float maximumPosition = Math.max(0.0F, viewportSize - safeWidgetSize);
      if (Float.isNaN(position)) {
         return 0.0F;
      }

      return Math.max(0.0F, Math.min(position, maximumPosition));
   }

   /** Invalid dimensions must not poison the remaining stack coordinates. */
   static float stackExtent(float extent) {
      return Float.isFinite(extent) && extent > 0F ? extent : 0F;
   }

   /**
    * Return the leading or trailing stack edge. If the stack fits, reserve
    * space for every row before applying the preferred margin. On overflow
    * retain the anchor edge; individual widgets still use viewport clamping.
    */
   static float stackEdge(float viewport, float totalHeight, float inset, boolean bottom) {
      if (!Float.isFinite(viewport) || viewport <= 0F) return 0F;
      if (!Float.isFinite(totalHeight) || totalHeight >= viewport) return bottom ? viewport : 0F;
      float extent = Math.max(0F, totalHeight);
      float margin = Float.isFinite(inset) ? Math.max(0F, inset) : 0F;
      float available = viewport - extent;
      return bottom ? viewport - Math.min(margin, available) : Math.min(margin, available);
   }

   /** Limit a common presentation translation without changing stored positions or row spacing. */
   static double clampTranslation(double requested, float viewport, float leading, float extent) {
      if (!Double.isFinite(requested) || !Float.isFinite(viewport) || !Float.isFinite(leading)
         || !Float.isFinite(extent) || viewport <= 0F || extent <= 0F || leading < 0F
         || (double)leading + extent > viewport) return 0D;
      return Math.max(-(double)leading, Math.min(requested, (double)viewport - leading - extent));
   }

   /** Align content against an already sampled widget position, retaining arithmetic order. */
   static float contentX(float widgetX, float widgetWidth, float contentWidth,
                         boolean centered, int horizontalDirection) {
      if (centered) return widgetX + widgetWidth / 2.0F - contentWidth / 2.0F;
      return horizontalDirection == -1 ? widgetX + widgetWidth - contentWidth : widgetX;
   }

   /** Converts a viewport-clamped absolute coordinate to the renderer's normalized format. */
   public static float toNormalizedPosition(float position, float viewportSize, float widgetSize) {
      if (!Float.isFinite(viewportSize) || viewportSize <= 0.0F) {
         return 0.0F;
      }
      return clampToViewport(position, viewportSize, widgetSize) / viewportSize;
   }
}
