package dev.schizo.client.gui.components;

import java.util.LinkedHashMap;
import java.util.function.ToDoubleFunction;

/** Bounded fitted-label cache scoped to one stable font measurement identity. */
public final class FittedLabelCache {
   private static final int MAX_TEXT_LENGTH = 256;
   private final int capacity;
   private final LinkedHashMap<Key, String> labels = new LinkedHashMap<>(16, 0.75F, true);
   private Object identity;

   public FittedLabelCache(int capacity) {
      if (capacity <= 0) throw new IllegalArgumentException("Positive cache capacity required");
      this.capacity = capacity;
   }

   public synchronized String fit(String text, float width, Object fontIdentity, ToDoubleFunction<String> measure) {
      if (fontIdentity != this.identity || fontIdentity == null) {
         this.labels.clear();
         this.identity = fontIdentity;
      }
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

   private record Key(String text, float width) {}
}
