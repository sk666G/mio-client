package dev.schizo.client.gui.screens;

import java.util.function.ToDoubleFunction;

/** One viewport snapshot and one stable-font label layout per toolbar. */
final class FloatingBarCache {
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

   record Label(String text, float width) {}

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
         if (measured > width - 2 && !text.isEmpty()) {
            String shortened = text.substring(0, text.offsetByCodePoints(0, 1));
            if (!shortened.equals(text)) measured = measure.applyAsDouble(shortened);
            text = shortened;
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
