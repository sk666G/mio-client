package dev.schizo.client.gui.screens;

import java.util.function.ToDoubleFunction;

/** One short-lived layout for a stable font; failed measurements remain retryable. */
final class TooltipLayoutCache {
   private static final long MAX_AGE_NANOS = 500_000_000L;
   private ScreenTooltipLayout.Wrapped layout;
   private String text;
   private Object font;
   private float width;
   private int lines;
   private long sampledAt;

   ScreenTooltipLayout.Wrapped resolve(String text, float width, int lines, Object font, long now,
                                       ToDoubleFunction<String> measure) {
      long age = now - this.sampledAt;
      if (font != null && this.layout != null && font == this.font && text.equals(this.text)
         && width == this.width && lines == this.lines && age >= 0L && age < MAX_AGE_NANOS) {
         return this.layout;
      }
      this.clear();
      if (font == null) return ScreenTooltipLayout.wrap(text, width, lines, measure);
      class Measurement implements ToDoubleFunction<String> {
         boolean valid = true;

         @Override public double applyAsDouble(String value) {
            double measured = measure.applyAsDouble(value);
            if (!Double.isFinite(measured) || measured < 0D) this.valid = false;
            return measured;
         }
      }
      var measurement = new Measurement();
      var result = ScreenTooltipLayout.wrap(text, width, lines, measurement);
      if (measurement.valid && !result.lines().isEmpty()) {
         this.layout = result;
         this.text = text;
         this.font = font;
         this.width = width;
         this.lines = lines;
         this.sampledAt = now;
      }
      return result;
   }

   void clear() {
      this.layout = null;
      this.text = null;
      this.font = null;
   }
}
