package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

/** Shared measured caret and scrolling geometry for a clipped single-line editor. */
final class TextEditorGeometry {
   private TextEditorGeometry() {}

   private static double measuredWidth(String text, int offset, ToDoubleFunction<String> measure) {
      if (offset == 0) return 0D;
      double value = measure.applyAsDouble(text.substring(0, offset));
      return Double.isFinite(value) && value >= 0D && value <= Float.MAX_VALUE ? value : Double.NaN;
   }

   static float width(String text, int offset, ToDoubleFunction<String> measure) {
      double value = measuredWidth(text, offset, measure);
      return Double.isNaN(value) ? 0F : (float)value;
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
         if (offset == 0) return 0F;
         for (int i = 0; i < this.size; i++) {
            if (this.offsets[i] == offset) return this.widths[i];
         }
         double value = measuredWidth(this.text, offset, measure);
         if (Double.isNaN(value)) return 0F;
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
      return caretAt(text, pointer, measure, 0);
   }

   /** A failed hit test returns the caller's current caret instead of moving it. */
   static int caretAt(String text, double pointer, ToDoubleFunction<String> measure, int fallback) {
      if (!Double.isFinite(pointer)) return fallback;
      if (pointer <= 0) return 0;
      double total = measuredWidth(text, text.length(), measure);
      if (Double.isNaN(total)) return fallback;
      if (pointer >= total) return text.length();
      // Search code-point indices, never UTF-16 halves. Prefix widths use the active font.
      int lo = 0, hi = text.codePointCount(0, text.length());
      while (lo < hi) {
         int mid = lo + (hi - lo) / 2;
         int start = text.offsetByCodePoints(0, mid);
         int end = text.offsetByCodePoints(start, 1);
         double left = measuredWidth(text, start, measure);
         double right = measuredWidth(text, end, measure);
         if (Double.isNaN(left) || Double.isNaN(right) || right < left) return fallback;
         double threshold = (left + right) / 2;
         if (pointer < threshold) hi = mid;
         else lo = mid + 1;
      }
      return text.offsetByCodePoints(0, lo);
   }
}
