package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BlurWorkPolicyTest {
   @Test void zeroRadiusAndInvalidValuesSkipBlur() {
      for (float radius : new float[]{0F, -0F, -1F, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY}) {
         assertFalse(BlurWorkPolicy.hasEffectiveRadius(radius));
      }
   }

   @Test void positiveRadiusPreservesExistingEffectsEvenDuringOpening() {
      assertTrue(BlurWorkPolicy.hasEffectiveRadius(Float.MIN_VALUE));
      assertTrue(BlurWorkPolicy.hasEffectiveRadius(0.01F));
      assertTrue(BlurWorkPolicy.hasEffectiveRadius(6F));
      assertTrue(BlurWorkPolicy.hasEffectiveRadius(16F));
   }

   @Test void maskRequiresNonEmptyDimensions() {
      assertTrue(BlurWorkPolicy.hasMaskArea(1, 1));
      assertFalse(BlurWorkPolicy.hasMaskArea(0, 20));
      assertFalse(BlurWorkPolicy.hasMaskArea(20, 0));
      assertFalse(BlurWorkPolicy.hasMaskArea(-1, 20));
   }
}
