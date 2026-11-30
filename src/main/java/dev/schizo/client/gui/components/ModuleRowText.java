package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Fits labels without splitting a Unicode code point or encroaching on controls. */
final class ModuleRowText {
   private ModuleRowText() {}

   static String fit(String text, float width, ToDoubleFunction<String> measure) {
      if (width <= 0) return "";
      if (measure.applyAsDouble(text) <= width) return text;
      String suffix = "...";
      if (measure.applyAsDouble(suffix) > width) return "";
      int end = text.length();
      while (end > 0) {
         end = text.offsetByCodePoints(end, -1);
         String candidate = text.substring(0, end) + suffix;
         if (measure.applyAsDouble(candidate) <= width) return candidate;
      }
      return suffix;
   }

   static float labelWidth(float rowWidth, boolean favorite, boolean expand) {
      return Math.max(0, rowWidth - 7 - 4 - (favorite ? 14 : 0) - (expand ? 10 : 0));
   }

   static float favoriteLeft(float right, boolean expand) {
      return right - 4 - (expand ? 10 : 0) - 14;
   }
}
