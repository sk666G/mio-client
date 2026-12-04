package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Fits labels without splitting a Unicode code point or encroaching on controls. */
final class ModuleRowText {
   private ModuleRowText() {}

   static String fit(String text, float width, ToDoubleFunction<String> measure) {
      return MeasuredControlText.fit(text, width, measure);
   }

   /**
    * Keep normal typography for fitting labels. Use only a modest reduction
    * when it recovers the complete name; otherwise prefer a readable ellipsis.
    */
   static float nameScale(float measuredWidth, float availableWidth) {
      if (!Float.isFinite(measuredWidth) || !Float.isFinite(availableWidth)
         || measuredWidth <= 0F || availableWidth <= 0F || measuredWidth <= availableWidth) return 1F;
      if (measuredWidth * 0.95F <= availableWidth) return 0.95F;
      return measuredWidth * 0.9F <= availableWidth ? 0.9F : 1F;
   }

   /** Never display a broken bracketed shortcut or a misleading partial key name. */
   static String fitStatus(String status, float width, ToDoubleFunction<String> measure) {
      if (status.isEmpty() || !Float.isFinite(width) || width <= 0F) return "";
      if (fits(status, width, measure)) return status;
      int open = status.indexOf('[');
      if (open < 0 || !status.endsWith("]")) return "";
      String key = status.substring(open + 1, status.length() - 1);
      String compact = switch (key) {
         case "RIGHT_SHIFT", "RIGHT SHIFT" -> "RSHIFT";
         case "LEFT_SHIFT", "LEFT SHIFT" -> "LSHIFT";
         case "RIGHT_CONTROL", "RIGHT CONTROL", "RIGHT_CTRL", "RIGHT CTRL" -> "RCTRL";
         case "LEFT_CONTROL", "LEFT CONTROL", "LEFT_CTRL", "LEFT CTRL" -> "LCTRL";
         case "RIGHT_ALT", "RIGHT ALT" -> "RALT";
         case "LEFT_ALT", "LEFT ALT" -> "LALT";
         case "PAGE_UP", "PAGE UP" -> "PGUP";
         case "PAGE_DOWN", "PAGE DOWN" -> "PGDN";
         default -> null;
      };
      // The full label already failed measurement. Never construct or measure
      // an identical fallback when no shorter representation exists.
      if (compact == null) return "";
      String candidate = status.substring(0, open) + "[" + compact + "]";
      return fits(candidate, width, measure) ? candidate : "";
   }

   private static boolean fits(String text, float width, ToDoubleFunction<String> measure) {
      double measured = measure.applyAsDouble(text);
      return Double.isFinite(measured) && measured >= 0 && measured <= width;
   }

   static boolean showFavoriteControl(boolean docked, boolean preferencesAvailable) {
      return docked && preferencesAvailable;
   }

   static float nameInset(boolean refined) {
      return refined ? 5F : 7F;
   }

   static float labelWidth(float rowWidth, boolean favorite, boolean expand) {
      return labelWidth(rowWidth, favorite, expand, false);
   }

   static float labelWidth(float rowWidth, boolean favorite, boolean expand, boolean refined) {
      return Math.max(0, rowWidth - nameInset(refined) - 4 - (favorite ? 14 : 0) - (expand ? 10 : 0));
   }

   /** Center of the reserved ten-unit slot; matches the floating category header. */
   static float indicatorCenterX(float right) {
      return right - 9F;
   }

   /** Floating module rows use the same half-open viewport as the drawn content. */
   static boolean visibleRowHit(double x, double y, int left, int width, int top,
                                int height, int clipTop, int clipBottom) {
      return dev.schizo.client.gui.AnimatedRowClip.contains(x, y, left, width,
         top, height, clipTop, clipBottom);
   }

   static float favoriteLeft(float right, boolean expand) {
      return right - 4 - (expand ? 10 : 0) - 14;
   }
}
