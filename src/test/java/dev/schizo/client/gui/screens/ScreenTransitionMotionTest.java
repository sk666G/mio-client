package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScreenTransitionMotionTest {
   @Test
   void openingAndClosingAreBoundedAndMonotonic() {
      float previousOpen = 0.0F;
      float previousClose = 1.0F;
      for (long elapsed = 0; elapsed <= ScreenTransitionMotion.DURATION_NANOS; elapsed += 1_000_000L) {
         float open = ScreenTransitionMotion.opacity(0.0F, 1.0F, elapsed);
         float close = ScreenTransitionMotion.opacity(1.0F, 0.0F, elapsed);
         assertTrue(open >= previousOpen && open <= 1.0F);
         assertTrue(close <= previousClose && close >= 0.0F);
         previousOpen = open;
         previousClose = close;
      }
      assertEquals(1.0F, previousOpen);
      assertEquals(0.0F, previousClose);
   }

   @Test
   void interruptedOpeningClosesWithoutJumpingToFullOpacity() {
      float visible = ScreenTransitionMotion.opacity(0.0F, 1.0F, 90_000_000L);
      assertEquals(0.5F, visible);
      assertEquals(visible, ScreenTransitionMotion.opacity(visible, 0.0F, 0L));
      assertEquals(0.25F, ScreenTransitionMotion.opacity(visible, 0.0F, 45_000_000L));
      assertEquals(0.0F, ScreenTransitionMotion.opacity(visible, 0.0F, 90_000_000L));
   }

   @Test
   void settledAndOutOfRangeTimesReturnExactEndpoints() {
      assertEquals(1.0F, ScreenTransitionMotion.opacity(1.0F, 1.0F, 0L));
      assertEquals(0.0F, ScreenTransitionMotion.opacity(0.0F, 0.0F, 0L));
      assertEquals(0.0F, ScreenTransitionMotion.opacity(0.0F, 1.0F, -1L));
      assertEquals(1.0F, ScreenTransitionMotion.opacity(0.0F, 1.0F, Long.MAX_VALUE));
   }
}
