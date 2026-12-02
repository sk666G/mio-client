package dev.schizo.client.gui.screens;

/** Pure layout math for keeping ClickGUI panels visible without rewriting the saved UI scale. */
final class ClickGuiLayout {
   private static final float MIN_EFFECTIVE_SCALE = 0.1F;

   private ClickGuiLayout() {
   }

   /** Retain the canonical row when it fits, otherwise compress its travel into the viewport. */
   static int defaultX(int nominalX, int panelWidth, int rowWidth, double viewportWidth) {
      if (!Double.isFinite(viewportWidth) || viewportWidth <= 0) return 0;
      double span = Math.max(0, viewportWidth - panelWidth);
      if (viewportWidth >= rowWidth) return clampCoordinate(nominalX, span);
      int nominalSpan = Math.max(1, rowWidth - panelWidth);
      return clampCoordinate(Math.round(nominalX * Math.min(1.0, span / nominalSpan)), span);
   }

   static int clampCoordinate(long coordinate, double span) {
      if (!Double.isFinite(span) || span <= 0) return 0;
      return (int)Math.clamp(coordinate, 0L, (long)Math.min(Integer.MAX_VALUE, Math.floor(span)));
   }

   record DragPosition(int x, int y) {}

   /** Resolve a release atomically, retaining the last displayed position on invalid input. */
   static DragPosition releasePosition(int currentX, int currentY, double pointerX, double pointerY,
                                       double scale, int offsetX, int offsetY, double spanX, double spanY) {
      if (!Double.isFinite(scale) || scale <= 0D || !Double.isFinite(pointerX) || !Double.isFinite(pointerY)) {
         return new DragPosition(clampCoordinate(currentX, spanX), clampCoordinate(currentY, spanY));
      }
      double x = pointerX / scale, y = pointerY / scale;
      if (!Double.isFinite(x) || !Double.isFinite(y)) {
         return new DragPosition(clampCoordinate(currentX, spanX), clampCoordinate(currentY, spanY));
      }
      // Subtract in double precision before narrowing so a huge pointer cannot wrap an integer.
      return new DragPosition(clampCoordinate((long)(x < 0D ? Math.ceil(x) - offsetX : Math.floor(x) - offsetX), spanX),
         clampCoordinate((long)(y < 0D ? Math.ceil(y) - offsetY : Math.floor(y) - offsetY), spanY));
   }

   static float fitScale(
      float preferredScale,
      int viewportWidth,
      double baseMultiplier,
      int requiredWidth
   ) {
      // A corrupted/non-finite setting must never reach the pose-stack transform.
      if (!Float.isFinite(preferredScale) || preferredScale <= 0.0F) return 1.0F;
      if (viewportWidth <= 0 || !Double.isFinite(baseMultiplier)
         || baseMultiplier <= 0.0D || requiredWidth <= 0) return preferredScale;

      double availableAtPreferred = viewportWidth / baseMultiplier / preferredScale;
      if (availableAtPreferred >= requiredWidth) return preferredScale;

      double fittedValue = viewportWidth / baseMultiplier / requiredWidth;
      if (!Double.isFinite(fittedValue)) return preferredScale;
      float fitted = (float)fittedValue;
      if (!Float.isFinite(fitted)) return preferredScale;
      return Math.max(MIN_EFFECTIVE_SCALE, Math.min(preferredScale, fitted));
   }
}
