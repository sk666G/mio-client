package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Shared measured caret and scrolling geometry for a clipped single-line editor. */
final class TextEditorGeometry {
   private TextEditorGeometry() {}

   static float width(String text, int offset, ToDoubleFunction<String> measure) {
      double value = measure.applyAsDouble(text.substring(0, offset));
      return Double.isFinite(value) && value >= 0 && value <= Float.MAX_VALUE ? (float)value : 0F;
   }

   static float scroll(float previous, float caret, float total, float available) {
      if (!Float.isFinite(available) || available <= 0) return 0;
      float max = Math.max(0, total - available);
      float offset = Math.max(0, Math.min(max, previous));
      if (caret < offset) offset = caret;
      if (caret > offset + available) offset = caret - available;
      return Math.max(0, Math.min(max, offset));
   }

   static int caretAt(String text, double pointer, ToDoubleFunction<String> measure) {
      if (Double.isNaN(pointer) || pointer <= 0) return 0;
      if (pointer >= width(text, text.length(), measure)) return text.length();
      // Search code-point indices, never UTF-16 halves. Prefix widths use the active font.
      int lo = 0, hi = text.codePointCount(0, text.length());
      while (lo < hi) {
         int mid = lo + (hi - lo) / 2;
         int start = text.offsetByCodePoints(0, mid);
         int end = text.offsetByCodePoints(start, 1);
         double threshold = ((double)width(text, start, measure) + width(text, end, measure)) / 2;
         if (pointer < threshold) hi = mid;
         else lo = mid + 1;
      }
      return text.offsetByCodePoints(0, lo);
   }
}
