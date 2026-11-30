package dev.schizo.client.gui.components;

import java.util.LinkedHashMap;
import java.util.function.ToDoubleFunction;

/** Bounded fitted-label cache scoped to one stable font measurement identity. */
public final class FittedLabelCache {
   private static final int MAX_TEXT_LENGTH = 256;
   private final int capacity;
   private final LinkedHashMap<Key, String> labels = new LinkedHashMap<>(16, 0.75F, true);
   private final LinkedHashMap<String, Float> widths = new LinkedHashMap<>(16, 0.75F, true);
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
      var key = new Key(text, width);
      String cached = this.labels.get(key);
      if (cached != null) return cached;
      String result = MeasuredControlText.fit(text, width, measure);
      this.labels.put(key, result);
      if (this.labels.size() > this.capacity) this.labels.pollFirstEntry();
      return result;
   }

   /** Cache repeated alignment measurements only while the font identity is stable. */
   public synchronized float width(String text, Object fontIdentity, ToDoubleFunction<String> measure) {
      this.selectIdentity(fontIdentity);
      boolean cacheable = fontIdentity != null && text.length() <= MAX_TEXT_LENGTH;
      if (cacheable) {
         Float cached = this.widths.get(text);
         if (cached != null) return cached;
      }
      double measured = measure.applyAsDouble(text);
      if (!Double.isFinite(measured) || measured < 0D || measured > Float.MAX_VALUE) return 0F;
      float result = (float)measured;
      if (cacheable) {
         this.widths.put(text, result);
         if (this.widths.size() > this.capacity) this.widths.pollFirstEntry();
      }
      return result;
   }

   private void selectIdentity(Object fontIdentity) {
      if (fontIdentity != this.identity || fontIdentity == null) {
         this.labels.clear();
         this.widths.clear();
         this.identity = fontIdentity;
      }
   }

   private record Key(String text, float width) {}
}
