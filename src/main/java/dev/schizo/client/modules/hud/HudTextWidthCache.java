package dev.schizo.client.modules.hud;

import java.util.function.ToDoubleFunction;

/** One measurement per unchanged label and stable font identity. */
final class HudTextWidthCache {
   private String text;
   private Object fontIdentity;
   private float width;

   float measure(String text, Object identity, ToDoubleFunction<String> measure) {
      if (identity != null && identity == this.fontIdentity && text.equals(this.text)) return this.width;
      double raw = measure.applyAsDouble(text);
      boolean valid = Double.isFinite(raw) && raw >= 0D && raw <= Float.MAX_VALUE;
      float measured = valid ? (float)raw : 0F;
      if (identity == null || !valid) {
         this.clear();
         return measured;
      }
      this.text = text;
      this.fontIdentity = identity;
      this.width = measured;
      return measured;
   }

   void clear() {
      this.text = null;
      this.fontIdentity = null;
      this.width = 0;
   }
}
