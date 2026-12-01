package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Shared measured caret and scrolling geometry for a clipped single-line editor. */
final class TextEditorGeometry {
   private TextEditorGeometry() {}

   static float width(String text, int offset, ToDoubleFunction<String> measure) {
      double value = measure.applyAsDouble(text.substring(0, offset));
      return Double.isFinite(value) && value >= 0 && value <= Float.MAX_VALUE ? (float)value : 0F;
   }

   /**
    * Four bounded prefix measurements shared by total width, caret and selection.
    * Unstable fonts reuse only within a single sample; invalid widths are retried.
    */
   static final class PrefixWidths {
      private final int[] offsets = new int[4];
      private final float[] widths = new float[4];
      private String text;
      private Object identity;
      private int size;
      private int next;

      void begin(String text, Object identity) {
         if (identity == null || identity != this.identity || !text.equals(this.text)) {
            this.clear();
            this.text = text;
            this.identity = identity;
         }
      }

      float width(int offset, ToDoubleFunction<String> measure) {
         for (int i = 0; i < this.size; i++) {
            if (this.offsets[i] == offset) return this.widths[i];
         }
         double value = measure.applyAsDouble(this.text.substring(0, offset));
         if (!Double.isFinite(value) || value < 0D || value > Float.MAX_VALUE) return 0F;
         float width = (float)value;
         this.offsets[this.next] = offset;
         this.widths[this.next] = width;
         this.next = (this.next + 1) % this.offsets.length;
         this.size = Math.min(this.size + 1, this.offsets.length);
         return width;
      }

      void clear() {
         this.text = null;
         this.identity = null;
         this.size = 0;
         this.next = 0;
      }
   }

   static float scroll(float previous, float caret, float total, float available) {
      if (!Float.isFinite(available) || available <= 0 || !Float.isFinite(total) || total <= 0) return 0;
      float max = Math.max(0, total - available);
      float offset = Float.isFinite(previous) ? Math.max(0, Math.min(max, previous)) : 0F;
      if (!Float.isFinite(caret)) return offset;
      caret = Math.max(0F, Math.min(total, caret));
      if (caret < offset) offset = caret;
      if (caret > offset + available) offset = caret - available;
      return Math.max(0, Math.min(max, offset));
   }

   static boolean validPointer(double x, double y) {
      return Double.isFinite(x) && Double.isFinite(y) && !(x == -1D && y == -1D);
   }

   static boolean shouldSampleRelease(double x, double y, double lastX) {
      return validPointer(x, y) && x != lastX;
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
