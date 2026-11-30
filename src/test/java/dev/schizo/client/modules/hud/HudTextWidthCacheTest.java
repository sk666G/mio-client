package dev.schizo.client.modules.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudTextWidthCacheTest {
   @Test void cachedVisibilityEasingMatchesOriginalCurveAndBounds() {
      assertEquals(0F, HudTextRow.easeVisibility(Float.NaN));
      assertEquals(0F, HudTextRow.easeVisibility(-1F));
      assertEquals(1F, HudTextRow.easeVisibility(2F));
      float previous = 0F;
      for (int i = 0; i <= 1000; i++) {
         float visibility = i / 1000F;
         float eased = HudTextRow.easeVisibility(visibility);
         assertEquals((float)(1D - Math.pow(1F - visibility, 4D)), eased, 0.000001F);
         assertTrue(eased >= previous);
         previous = eased;
      }
   }

   @Test void reusesOnlyMatchingTextAndFontIdentity() {
      var cache = new HudTextWidthCache();
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      java.util.function.ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      Object font = new Object();
      assertEquals(3F, cache.measure("FPS", font, measure));
      assertEquals(3F, cache.measure(new String("FPS"), font, measure));
      assertEquals(1, calls.get());
      assertEquals(4F, cache.measure("Ping", font, measure));
      assertEquals(4F, cache.measure("Ping", new Object(), measure));
      assertEquals(3, calls.get());
      cache.clear();
      cache.measure("FPS", font, measure);
      assertEquals(4, calls.get());
   }

   @Test void unstableMeasurementIdentityNeverReusesCachedWidths() {
      var cache = new HudTextWidthCache();
      Object font = new Object();
      assertEquals(10F, cache.measure("name", font, s -> 10));
      assertEquals(20F, cache.measure("name", null, s -> 20));
      assertEquals(30F, cache.measure("name", null, s -> 30));
      assertEquals(40F, cache.measure("name", font, s -> 40));
   }

   @Test void nonFiniteOrNegativeMeasurementsAreNotCached() {
      var cache = new HudTextWidthCache();
      Object font = new Object();
      assertEquals(0F, cache.measure("text", font, s -> Double.NaN));
      assertEquals(0F, cache.measure("text", font, s -> -1));
      assertEquals(12F, cache.measure("text", font, s -> 12));
   }
}
