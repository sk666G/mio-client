package dev.schizo.client.gui.screens;

/** Prefix completion for the ClickGUI search field, independent of caret position. */
final class ClickGuiSearchText {
   private ClickGuiSearchText() {
   }

   /**
    * Returns the remaining suffix for a matching normalized query, or null
    * when no nonempty prefix matches. An exact match has an empty suffix.
    */
   static String completionSuffix(String name, String normalizedQuery) {
      if (normalizedQuery.isEmpty() || normalizedQuery.length() > name.length()
         || !name.regionMatches(true, 0, normalizedQuery, 0, normalizedQuery.length())) {
         return null;
      }
      return name.substring(normalizedQuery.length());
   }

   /** Enter follows the same selection policy as the visible completion preview. */
   static String submittedQuery(String query, String completion, Selection selection) {
      return canAcceptCompletion(query.length(), selection) ? query + completion : query;
   }

   /** An exact match always wins, even if a longer prefix was registered first. */
   static String preferredSuffix(String current, String candidate) {
      return current == null || "".equals(candidate) ? candidate : current;
   }

   /** Normalize native selection endpoints before taking substrings. */
   static Selection selection(int textLength, int caret, int anchor) {
      int length = Math.max(0, textLength);
      int boundedCaret = Math.max(0, Math.min(length, caret));
      int boundedAnchor = Math.max(0, Math.min(length, anchor));
      return new Selection(Math.min(boundedCaret, boundedAnchor), Math.max(boundedCaret, boundedAnchor), boundedCaret);
   }

   /** Visible text, measured in the active font, without splitting surrogate pairs. */
   static Window window(String text, int caret, float available, java.util.function.ToDoubleFunction<String> measure) {
      caret = boundary(text, caret);
      if (!Float.isFinite(available) || available <= 0F) return new Window(caret, caret, "");
      int start = 0;
      while (start < caret && measuredWidth(text, start, caret, measure) > available)
         start = text.offsetByCodePoints(start, 1);
      int end = text.length();
      while (end > caret && measuredWidth(text, start, end, measure) > available)
         end = text.offsetByCodePoints(end, -1);
      return new Window(start, end, text.substring(start, end));
   }

   static int boundary(String text, int offset) {
      int bounded = Math.clamp(offset, 0, text.length());
      if (bounded > 0 && bounded < text.length() && Character.isLowSurrogate(text.charAt(bounded))
         && Character.isHighSurrogate(text.charAt(bounded - 1))) bounded--;
      return bounded;
   }

   private static double measuredWidth(String text, int start, int end,
                                        java.util.function.ToDoubleFunction<String> measure) {
      double width = measure.applyAsDouble(text.substring(start, end));
      return Double.isFinite(width) && width >= 0D && width <= Float.MAX_VALUE ? width : Double.POSITIVE_INFINITY;
   }

   /** An empty prefix has no advance, even when the font includes label padding. */
   static float prefixWidth(String text, int start, int end, java.util.function.ToDoubleFunction<String> measure) {
      if (start >= end) return 0F;
      double width = measure.applyAsDouble(text.substring(start, end));
      return Double.isFinite(width) && width >= 0D && width <= Float.MAX_VALUE ? (float)width : 0F;
   }

   static int caretAt(Window window, String text, double pointer, java.util.function.ToDoubleFunction<String> measure) {
      return caretAt(window, text, pointer, measure, window.start());
   }

   /** The caller may use a sentinel to leave the existing selection untouched. */
   static int caretAt(Window window, String text, double pointer, java.util.function.ToDoubleFunction<String> measure, int fallback) {
      if (!Double.isFinite(pointer)) return fallback;
      if (pointer <= 0) return window.start();
      int previous = window.start();
      double previousWidth = 0;
      for (int next = previous; next < window.end();) {
         next = text.offsetByCodePoints(next, 1);
         double width = measuredWidth(text, window.start(), next, measure);
         if (!Double.isFinite(width) || width < previousWidth) return fallback;
         if (pointer < (previousWidth + width) / 2.0) return previous;
         previous = next;
         previousWidth = width;
      }
      return window.end();
   }

   /** Retain only successful measurements made with a stable font identity. */
   static final class WindowCache {
      private String text;
      private Object font;
      private int caret;
      private float available;
      private Window cached;

      Window resolve(String text, int caret, float available, Object font,
                     java.util.function.ToDoubleFunction<String> measure) {
         int boundedCaret = boundary(text, caret);
         if (font != null && font == this.font && this.cached != null
            && text.equals(this.text) && boundedCaret == this.caret && available == this.available) {
            return this.cached;
         }
         this.clear();
         if (font == null || !Float.isFinite(available) || available <= 0F)
            return window(text, boundedCaret, available, measure);

         class Measurement implements java.util.function.ToDoubleFunction<String> {
            boolean valid = true;

            @Override
            public double applyAsDouble(String value) {
               double width = measure.applyAsDouble(value);
               if (!Double.isFinite(width) || width < 0D || width > Float.MAX_VALUE) this.valid = false;
               return width;
            }
         }
         var measurement = new Measurement();
         Window result = window(text, boundedCaret, available, measurement);
         if (measurement.valid) {
            this.text = text;
            this.font = font;
            this.caret = boundedCaret;
            this.available = available;
            this.cached = result;
         }
         return result;
      }

      void clear() {
         this.text = null;
         this.font = null;
         this.cached = null;
      }
   }

   /** Ghost text is useful only at the end of an unselected, visible query. */
   static boolean canPreviewCompletion(int textLength, Window window, Selection selection) {
      return window.end() == textLength && canAcceptCompletion(textLength, selection);
   }

   /** Explicit Tab completion must not overwrite an active selection or a middle-of-query edit. */
   static boolean canAcceptCompletion(int textLength, Selection selection) {
      return selection.caret() == textLength && selection.start() == selection.end();
   }

   record Window(int start, int end, String text) { }
   record Selection(int start, int end, int caret) { }
}
