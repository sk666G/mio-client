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

   static float favoriteLeft(float right, boolean expand) {
      return right - 4 - (expand ? 10 : 0) - 14;
   }
}
