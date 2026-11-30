package dev.schizo.client.gui.screens;

import java.util.function.ToDoubleFunction;

/** One viewport snapshot and one stable-font label layout per toolbar. */
final class FloatingBarCache {
   private static final String[] SEARCH_HINTS = {"Search [Ctrl+F]  |  Navigate [Tab]", "Search  [Ctrl+F]", "Search"};
   private FloatingGuiBar geometry;
   private int viewportWidth, viewportHeight;
   private Object fontIdentity;
   private int toolWidth;
   private String[] fullLabels, shortLabels;
   private Label[] labels;

   FloatingGuiBar geometry(int width, int height) {
      if (this.geometry == null || width != this.viewportWidth || height != this.viewportHeight) {
         this.geometry = FloatingGuiBar.fit(width, height);
         this.viewportWidth = width;
         this.viewportHeight = height;
      }
      return this.geometry;
   }

   private FloatingGuiBar searchGeometry;
   private int searchViewportWidth, searchViewportHeight;

   FloatingGuiBar searchGeometry(int width, int height) {
      if (this.searchGeometry == null || width != this.searchViewportWidth || height != this.searchViewportHeight) {
         this.searchGeometry = FloatingGuiBar.searchOnly(width, height);
         this.searchViewportWidth = width;
         this.searchViewportHeight = height;
      }
      return this.searchGeometry;
   }

   record Label(String text, float width) {}

   private static boolean fits(double measured, double available) {
      return Double.isFinite(measured) && measured >= 0 && measured <= available;
   }

   /** Prefer the longest complete hint that fits; do not draw through the clear-button area. */
   static String searchHint(float available, ToDoubleFunction<String> measure) {
      if (!Float.isFinite(available) || available <= 0) return "";
      for (String candidate : SEARCH_HINTS) {
         if (fits(measure.applyAsDouble(candidate), available)) return candidate;
      }
      return "";
   }

   Label[] labels(int width, Object identity, String[] full, String[] abbreviated, ToDoubleFunction<String> measure) {
      if (identity != null && identity == this.fontIdentity && width == this.toolWidth
            && full == this.fullLabels && abbreviated == this.shortLabels && this.labels != null) {
         return this.labels;
      }
      if (full.length != abbreviated.length) throw new IllegalArgumentException("Mismatched toolbar labels");
      Label[] next = new Label[full.length];
      for (int i = 0; i < full.length; i++) {
         String text = full[i];
         double measured = measure.applyAsDouble(text);
         if (measured + 6 > width) {
            text = abbreviated[i];
            measured = text.equals(full[i]) ? measured : measure.applyAsDouble(text);
         }
         if (!fits(measured, width - 2) && !text.isEmpty()) {
            String shortened = text.substring(0, text.offsetByCodePoints(0, 1));
            if (!shortened.equals(text)) measured = measure.applyAsDouble(shortened);
            text = shortened;
         }
         // The final glyph must still fit inside its button.
         if (!fits(measured, width - 2)) {
            text = "";
            measured = 0;
         }
         next[i] = new Label(text, (float)measured);
      }
      this.fontIdentity = identity;
      this.toolWidth = width;
      this.fullLabels = full;
      this.shortLabels = abbreviated;
      this.labels = identity == null ? null : next;
      return next;
   }
}
