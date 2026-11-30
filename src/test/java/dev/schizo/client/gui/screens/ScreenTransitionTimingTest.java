package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScreenTransitionTimingTest {
   @Test void closingMidOpeningPreservesOpacityAndRemainingDuration() {
      long duration = 180_000_000L;
      long now = 1_000_000_000L;
      float before = ScreenTransitionTiming.opacity(now, now - duration / 4, duration, false);
      long start = ScreenTransitionTiming.closingStart(now, duration, before);
      assertEquals(0.25F, before, 0.0001F);
      assertEquals(before, ScreenTransitionTiming.opacity(now, start, duration, true), 0.0001F);
      assertFalse(ScreenTransitionTiming.complete(now, start, duration, false));
      assertTrue(ScreenTransitionTiming.complete(now + duration / 4, start, duration, false));
      assertEquals(0F, ScreenTransitionTiming.opacity(now + duration / 4, start, duration, true));
   }

   @Test void fullyOpenScreenRetainsFullCloseDuration() {
      long start = ScreenTransitionTiming.closingStart(1000L, 180L, 1F);
      assertEquals(1000L, start);
      assertFalse(ScreenTransitionTiming.complete(1179L, start, 180L, false));
      assertTrue(ScreenTransitionTiming.complete(1180L, start, 180L, false));
   }

   @Test void reducedMotionAndInvalidDurationCompleteImmediately() {
      assertTrue(ScreenTransitionTiming.complete(10L, 10L, 180L, true));
      assertTrue(ScreenTransitionTiming.complete(10L, 10L, 0L, false));
      assertEquals(0F, ScreenTransitionTiming.opacity(10L, 10L, 0L, true));
      assertEquals(1F, ScreenTransitionTiming.opacity(10L, 10L, 0L, false));
      assertEquals(10L, ScreenTransitionTiming.closingStart(10L, 180L, Float.NaN));
   }
}
