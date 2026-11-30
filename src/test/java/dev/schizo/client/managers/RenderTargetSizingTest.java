package dev.schizo.client.managers;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RenderTargetSizingTest {
   @Test void rejectsInvalidScalesBeforeAllocation() {
      assertThrows(IllegalArgumentException.class, () -> new RenderTargetSizing(0, 100, 100));
      assertThrows(IllegalArgumentException.class, () -> RenderTargetSizing.requireScale(-1));
      assertEquals(1, RenderTargetSizing.dimension(0, 2));
      assertEquals(1, RenderTargetSizing.dimension(1, 4));
   }

   @Test void skipsSameEffectiveSizeAndResizesOnlyWhenNecessary() {
      var sizing = new RenderTargetSizing(2, 800, 600);
      sizing.resizeIfNeeded(801, 601, (w,h) -> fail("Identical scaled size"));
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      sizing.resizeIfNeeded(802, 601, (w,h) -> {
         assertEquals(401, w);
         assertEquals(300, h);
         calls.incrementAndGet();
      });
      sizing.resizeIfNeeded(803, 601, (w,h) -> fail("Already resized"));
      assertEquals(1, calls.get());
   }

   @Test void failedAllocationIsRetriedEvenAtPreviousDimensions() {
      var sizing = new RenderTargetSizing(1, 800, 600);
      assertThrows(IllegalStateException.class, () -> sizing.resizeIfNeeded(1024, 768,
         (w,h) -> { throw new IllegalStateException("allocation failed"); }));
      assertEquals(800, sizing.width());
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      sizing.resizeIfNeeded(800, 600, (w,h) -> calls.incrementAndGet());
      sizing.resizeIfNeeded(800, 600, (w,h) -> fail("Recovered allocation should be retained"));
      assertEquals(1, calls.get());
   }
}
