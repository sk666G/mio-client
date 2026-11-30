package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StudioMotionTimingTest {
   @Test void respectsConfiguredSpeed() {
      assertEquals(360L, StudioMotionTiming.durationMillis(180L, 0.5F));
      assertEquals(180L, StudioMotionTiming.durationMillis(180L, 1.0F));
      assertEquals(90L, StudioMotionTiming.durationMillis(180L, 2.0F));
      assertEquals(72L, StudioMotionTiming.durationMillis(180L, 2.5F));
   }

   @Test void invalidSpeedFallsBackAndExtremeSpeedIsBounded() {
      for (float speed : new float[]{Float.NaN, Float.POSITIVE_INFINITY, 0.0F, -1.0F})
         assertEquals(120L, StudioMotionTiming.durationMillis(120L, speed));
      assertEquals(240L, StudioMotionTiming.durationMillis(120L, Float.MIN_VALUE));
      assertEquals(48L, StudioMotionTiming.durationMillis(120L, Float.MAX_VALUE));
   }

   @Test void immediateAndVeryShortTransitionsRemainValid() {
      assertEquals(0L, StudioMotionTiming.durationMillis(0L, 1.0F));
      assertEquals(0L, StudioMotionTiming.durationMillis(-1L, 1.0F));
      assertEquals(1L, StudioMotionTiming.durationMillis(1L, 2.5F));
   }
}
