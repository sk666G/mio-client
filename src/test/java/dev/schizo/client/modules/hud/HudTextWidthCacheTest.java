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

   @Test void rowSpacingCollapsesContinuouslyWithVisibility() {
      assertEquals(0F, HudTextRow.rowAdvance(9, 0F));
      assertEquals(10F, HudTextRow.rowAdvance(9, 1F));
      assertEquals(5F, HudTextRow.rowAdvance(9, 0.5F));
      assertEquals(0.01F, HudTextRow.rowAdvance(9, 0.001F), 0.000001F);
      assertEquals(0F, HudTextRow.rowAdvance(9, Float.NaN));
      float previous = 0F;
      for (int i = 0; i <= 1000; i++) {
         float next = HudTextRow.rowAdvance(9, HudTextRow.easeVisibility(i / 1000F));
         assertTrue(next >= previous && next <= 10F);
         previous = next;
      }
   }

   @Test void hiddenRowsResetWidthAndVisibleRowsKeepRefreshingText() {
      boolean prior = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(true);
         var drawn = new java.util.concurrent.atomic.AtomicBoolean(false);
         var calls = new java.util.concurrent.atomic.AtomicInteger();
         var row = new HudTextRow(() -> net.minecraft.network.chat.Component.literal("row " + calls.incrementAndGet()), drawn::get);
         row.updateVisibility();
         row.updateVisibility();
         assertEquals(0, calls.get());
         assertEquals(0F, row.getEasedVisibility());
         drawn.set(true);
         row.updateVisibility();
         assertEquals(1F, row.getVisibility());
         assertEquals(1F, row.getEasedVisibility());
         row.updateVisibility();
         assertEquals("row 2", row.getText().getString());
         row.widthAnimation.setValue(20F);
         drawn.set(false);
         row.updateVisibility();
         assertEquals(0F, row.getVisibility());
         assertEquals(0F, row.getEasedVisibility());
         assertEquals(0F, row.widthAnimation.getValue());
         assertEquals(0F, row.prepareRenderWidth(false));
         row.updateVisibility();
         assertEquals(2, calls.get());
         drawn.set(true);
         row.updateVisibility();
         assertEquals("row 3", row.getText().getString());
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(prior);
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

   @Test void sharedMeasurementInvalidatesAcrossFallbackAndReplacementAtlases() {
      var cache = new HudTextWidthCache();
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      Object originalAtlas = new Object();
      Object replacementAtlas = new Object();
      assertEquals(20F, cache.measure("FPS 60", originalAtlas, s -> { calls.incrementAndGet(); return 20; }));
      // A second consumer can reuse the same stable measurement.
      assertEquals(20F, cache.measure("FPS 60", originalAtlas, s -> { calls.incrementAndGet(); return 99; }));
      assertEquals(1, calls.get());
      // An unchanged label must be measured again with an unstable fallback.
      assertEquals(22F, cache.measure("FPS 60", null, s -> 22));
      assertEquals(24F, cache.measure("FPS 60", null, s -> 24));
      assertEquals(26F, cache.measure("FPS 60", replacementAtlas, s -> 26));
      assertEquals(26F, cache.measure("FPS 60", replacementAtlas, s -> 99));
      assertEquals(28F, cache.measure("FPS 61", replacementAtlas, s -> 28));
      assertEquals(30F, cache.measure("FPS 61", originalAtlas, s -> 30));
   }

   @Test void nonFiniteOrNegativeMeasurementsAreNotCached() {
      var cache = new HudTextWidthCache();
      Object font = new Object();
      assertEquals(0F, cache.measure("text", font, s -> Double.NaN));
      assertEquals(0F, cache.measure("text", font, s -> -1));
      // Narrowing first could hide a negative value as signed zero, or round
      // an out-of-range double down to a finite Float.MAX_VALUE.
      assertEquals(0F, cache.measure("text", font, s -> -Double.MIN_VALUE));
      assertEquals(0F, cache.measure("text", font, s -> Math.nextUp((double)Float.MAX_VALUE)));
      assertEquals(12F, cache.measure("text", font, s -> 12));
   }
}
