package dev.schizo.client.gui.components;

import java.util.LinkedHashMap;
import java.util.function.ToDoubleFunction;

/** Bounded fitted-label cache scoped to one stable font measurement identity. */
public final class FittedLabelCache {
   private static final int MAX_TEXT_LENGTH = 256;
   private final int capacity;
   private final LinkedHashMap<Key, String> labels = new LinkedHashMap<>(16, 0.75F, true);
   private final LinkedHashMap<String, Double> widths = new LinkedHashMap<>(16, 0.75F, true);
   private Object identity;

   public FittedLabelCache(int capacity) {
      if (capacity <= 0) throw new IllegalArgumentException("Positive cache capacity required");
      this.capacity = capacity;
   }

   public synchronized String fit(String text, float width, Object fontIdentity, ToDoubleFunction<String> measure) {
      this.selectIdentity(fontIdentity);
      if (!Float.isFinite(width) || width <= 0) return "";
      if (fontIdentity == null || text.length() > MAX_TEXT_LENGTH) {
         return MeasuredControlText.fit(text, width, measure);
      }
      // Most row labels fit in full. An exact cached width is sufficient proof,
      // regardless of the current available width, without constructing a fit key.
      Double knownWidth = this.widths.get(text);
      if (knownWidth != null && knownWidth <= width) return text;

      var key = new Key(text, width);
      String cached = this.labels.get(key);
      if (cached != null) return cached;
      // A transient bad measurement must not freeze a fallback label until reload.
      class FitMeasurement implements ToDoubleFunction<String> {
         boolean valid = true;

         @Override public double applyAsDouble(String candidate) {
            double measured = FittedLabelCache.this.measureWidth(candidate, measure);
            if (!validMeasurement(measured)) this.valid = false;
            return measured;
         }
      }
      var measurement = new FitMeasurement();
      String result = MeasuredControlText.fit(text, width, measurement);
      // Full labels are already represented by their measured width.
      if (measurement.valid && !result.equals(text)) {
         this.labels.put(key, result);
         if (this.labels.size() > this.capacity) this.labels.pollFirstEntry();
      }
      return result;
   }

   /** Cache repeated alignment measurements only while the font identity is stable. */
   public synchronized float width(String text, Object fontIdentity, ToDoubleFunction<String> measure) {
      float measured = this.widthOrNaN(text, fontIdentity, measure);
      return Float.isNaN(measured) ? 0F : measured;
   }

   /** Distinguish invalid measurements from genuinely zero-width labels. */
   public synchronized float widthOrNaN(String text, Object fontIdentity, ToDoubleFunction<String> measure) {
      this.selectIdentity(fontIdentity);
      double measured = this.measureWidth(text, measure);
      return validMeasurement(measured) ? (float)measured : Float.NaN;
   }

   /** Share exact measurements across fitting and alignment without treating an invalid width as zero. */
   private double measureWidth(String text, ToDoubleFunction<String> measure) {
      boolean cacheable = this.identity != null && text.length() <= MAX_TEXT_LENGTH;
      if (cacheable) {
         Double cached = this.widths.get(text);
         if (cached != null) return cached;
      }
      double measured = measure.applyAsDouble(text);
      if (cacheable && validMeasurement(measured)) {
         this.widths.put(text, measured);
         if (this.widths.size() > this.capacity) this.widths.pollFirstEntry();
      }
      return measured;
   }

   private static boolean validMeasurement(double measured) {
      return Double.isFinite(measured) && measured >= 0D && measured <= Float.MAX_VALUE;
   }

   private void selectIdentity(Object fontIdentity) {
      if (fontIdentity != this.identity) {
         this.labels.clear();
         this.widths.clear();
         this.identity = fontIdentity;
      }
   }

   private record Key(String text, float width) {}
}
