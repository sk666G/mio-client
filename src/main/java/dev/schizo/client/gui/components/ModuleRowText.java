package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Fits labels without splitting a Unicode code point or encroaching on controls. */
final class ModuleRowText {
   private ModuleRowText() {}

   static String fit(String text, float width, ToDoubleFunction<String> measure) {
      return MeasuredControlText.fit(text, width, measure);
   }

   static float labelWidth(float rowWidth, boolean favorite, boolean expand) {
      return Math.max(0, rowWidth - 7 - 4 - (favorite ? 14 : 0) - (expand ? 10 : 0));
   }

   static float favoriteLeft(float right, boolean expand) {
      return right - 4 - (expand ? 10 : 0) - 14;
   }
}
