package dev.schizo.client.modules.hud;

import java.util.function.ToDoubleFunction;

/** One measurement per unchanged label and stable font identity. */
final class HudTextWidthCache {
   private String text;
   private Object fontIdentity;
   private float width;

   float measure(String text, Object identity, ToDoubleFunction<String> measure) {
      if (identity != null && identity == this.fontIdentity && text.equals(this.text)) return this.width;
      float measured = (float)measure.applyAsDouble(text);
      if (identity == null || !Float.isFinite(measured) || measured < 0) {
         this.clear();
         return Float.isFinite(measured) && measured >= 0 ? measured : 0;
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
