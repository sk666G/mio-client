package dev.schizo.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiMotionDurationTest {
   @Test void scalesDurationsAcrossSupportedSpeeds() {
      assertEquals(300L, UiMotionPolicy.durationMillis(150L, 0.5F));
      assertEquals(150L, UiMotionPolicy.durationMillis(150L, 1.0F));
      assertEquals(60L, UiMotionPolicy.durationMillis(150L, 2.5F));
   }

   @Test void invalidSpeedFallsBackToNormal() {
      for (float invalid : new float[]{0F, -1F, Float.NaN, Float.POSITIVE_INFINITY}) {
         assertEquals(110L, UiMotionPolicy.durationMillis(110L, invalid));
      }
   }

   @Test void durationsNeverBecomeNegativeOrAccidentallyZero() {
      assertEquals(0L, UiMotionPolicy.durationMillis(0L, 1F));
      assertEquals(0L, UiMotionPolicy.durationMillis(-1L, 1F));
      assertEquals(1L, UiMotionPolicy.durationMillis(1L, Float.MAX_VALUE));
      assertEquals(Long.MAX_VALUE, UiMotionPolicy.durationMillis(Long.MAX_VALUE, Float.MIN_VALUE));
   }
}
