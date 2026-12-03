package dev.schizo.client.gui.panels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class PanelBoundsTest {
   @org.junit.jupiter.api.Test void headerHitUsesInclusiveEdgesAndRejectsNonFinitePointer() {
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsHeader(10, 20, 92, 14, 10, 20));
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsHeader(10, 20, 92, 14, 102, 34));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsHeader(10, 20, 92, 14, 102.01, 34));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsHeader(10, 20, 92, 14, 10, 34.01));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsHeader(10, 20, 92, 14, Double.NaN, 20));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsHeader(10, 20, 92, 14, 10, Double.POSITIVE_INFINITY));
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsHeader(Integer.MAX_VALUE - 1, 0, 10, 10, (double)Integer.MAX_VALUE + 1, 5));
   }

   @Test
   void keepsTheHeaderReachableWhenThePanelExceedsTheWindow() {
      assertEquals(0, PanelBounds.clampPosition(54, 80, 120));
   }

   @Test
   void clampsSavedAndDraggedPositionsAtFractionalGuiScale() {
      assertEquals(12, PanelBounds.clampPosition(Integer.MAX_VALUE, 112.75, 100));
      assertEquals(0, PanelBounds.clampPosition(Integer.MIN_VALUE, 112.75, 100));
      assertEquals(7, PanelBounds.clampPosition(7, 112.75, 100));
   }   @Test
   void heightLimitNeverShrinksBelowThePanelHeader() {
      assertEquals(13, PanelBounds.ensureHeaderVisible(-40, 12));
      assertEquals(13, PanelBounds.ensureHeaderVisible(5, 12));
      assertEquals(90, PanelBounds.ensureHeaderVisible(90, 12));
   }


   @Test
   void animatedHeightAlwaysPreservesHeaderAndMatchesBodyProgress() {
      assertEquals(20, PanelBounds.visibleHeight(20, 100, 0.0F));
      assertEquals(40, PanelBounds.visibleHeight(20, 100, 0.25F));
      assertEquals(100, PanelBounds.visibleHeight(20, 100, 1.0F));
      assertEquals(20, PanelBounds.visibleHeight(20, 10, 0.5F));
      assertEquals(20, PanelBounds.visibleHeight(20, 100, Float.NaN));
      assertEquals(100, PanelBounds.visibleHeight(20, 100, 5.0F));
   }

   @Test
   void scrollingRetainsFractionalInputAndStopsAtBothBounds() {
      assertEquals(-0.5, PanelBounds.scrollBy(0, -0.025, 300, 100), 0.000001);
      assertEquals(-1.0, PanelBounds.scrollBy(-0.5, -0.025, 300, 100), 0.000001);
      assertEquals(-200.0, PanelBounds.scrollBy(0, -Double.MAX_VALUE, 300, 100));
      assertEquals(0.0, PanelBounds.scrollBy(-200, Double.MAX_VALUE, 300, 100));
      assertEquals(-50.0, PanelBounds.scrollBy(-50, Double.NaN, 300, 100));
      assertEquals(0.0, PanelBounds.clampScroll(-50, 80, 100));
      assertEquals(-20.0, PanelBounds.clampScroll(-200, 120, 100));
   }

   @Test void revealRowScrollsOnlyAsFarAsRequired() {
      assertEquals(-30.0, PanelBounds.revealRow(0, 110, 20, 20, 200, 100), 0.001);
      assertEquals(-30.0, PanelBounds.revealRow(-30, 80, 20, 20, 200, 100), 0.001);
      assertEquals(-10.0, PanelBounds.revealRow(-80, 30, 20, 20, 200, 100), 0.001);
      assertEquals(-100.0, PanelBounds.revealRow(0, 180, 20, 20, 200, 100), 0.001);
      assertEquals(0.0, PanelBounds.revealRow(0, 30, 20, 20, 90, 100), 0.001);
   }

   @Test void scrollTranslationMatchesFullLayoutAcrossFractionalAndClampedSamples() {
      assertEquals(0, PanelBounds.scrollPixelDelta(-0.25F, -0.75F));
      assertEquals(-1, PanelBounds.scrollPixelDelta(-0.75F, -1.25F));
      assertEquals(1, PanelBounds.scrollPixelDelta(-1.25F, -0.75F));
      float bounded = (float)PanelBounds.clampScroll(-75.5F, 120, 100);
      assertEquals(55, PanelBounds.scrollPixelDelta(-75.5F, bounded));
      for (float previous : new float[]{0F, -0.25F, -1.75F, -25.5F, -100F}) {
         for (float next : new float[]{0F, -0.75F, -2F, -20.25F, -100F}) {
            for (int unscrolledTop : new int[]{13, 30, 75, 120, 240}) {
               assertEquals(unscrolledTop + (int)next,
                  unscrolledTop + (int)previous + PanelBounds.scrollPixelDelta(previous, next));
            }
         }
      }
   }

   @Test void headerAlphaPreservesEveryConfiguredAlphaAtRestAndDuringAnimation() {
      for (int alpha = 0; alpha <= 255; alpha++) {
         assertEquals(alpha, PanelBounds.headerAlpha(alpha, PanelBounds.headerAlphaFactor(1F)));
         for (int sample = 0; sample <= 100; sample++) {
            float progress = sample / 100F;
            float oldFactor = progress * 0.5F + 0.5F;
            assertEquals(Math.round(alpha / 255F * oldFactor * 255F),
               PanelBounds.headerAlpha(alpha, PanelBounds.headerAlphaFactor(progress)));
         }
      }
      assertEquals(0.5F, PanelBounds.headerAlphaFactor(Float.NaN));
      assertEquals(0.5F, PanelBounds.headerAlphaFactor(-1F));
      assertEquals(1F, PanelBounds.headerAlphaFactor(2F));
   }

   @Test void floatingCategoryTitlesRemainReadableDuringSurfaceDimming() {
      assertEquals(0.85F, PanelBounds.floatingHeaderForeground(0.5F));
      assertEquals(1F, PanelBounds.floatingHeaderForeground(1F));
      assertEquals(0.85F, PanelBounds.floatingHeaderForeground(Float.NaN));
      assertEquals(0.85F, PanelBounds.floatingHeaderForeground(-1F));
      assertEquals(1F, PanelBounds.floatingHeaderForeground(2F));
      float previous = 0F;
      for (int i = 0; i <= 1000; i++) {
         float surface = PanelBounds.headerAlphaFactor(i / 1000F);
         float foreground = PanelBounds.floatingHeaderForeground(surface);
         org.junit.jupiter.api.Assertions.assertTrue(foreground >= previous);
         org.junit.jupiter.api.Assertions.assertTrue(foreground >= surface - 0.000001F);
         org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.headerAlpha(255, foreground) >= 217);
         org.junit.jupiter.api.Assertions.assertTrue(foreground <= 1F);
         previous = foreground;
      }
   }

   @Test void scrollFadeSkipsTransparentAndCollapsedGeometry() {
      assertEquals(0, PanelBounds.scrollFadeAlpha(0F, 1F, 100));
      assertEquals(0, PanelBounds.scrollFadeAlpha(0.001F, 1F, 100));
      assertEquals(0, PanelBounds.scrollFadeAlpha(1F, 0F, 100));
      assertEquals(0, PanelBounds.scrollFadeAlpha(1F, 1F, 0));
      assertEquals(0, PanelBounds.scrollFadeAlpha(Float.NaN, 1F, 100));
      assertEquals(76, PanelBounds.scrollFadeAlpha(1F, 1F, 100));
      assertEquals(38, PanelBounds.scrollFadeAlpha(1F, 0.5F, 100));
      for (int i = 0; i <= 100; i++) {
         float amount = i / 100F;
         for (float expansion : new float[]{0F, 0.25F, 0.5F, 1F}) {
            assertEquals((int)(0.3F * (amount * expansion) * 255F),
               PanelBounds.scrollFadeAlpha(amount, expansion, 100));
         }
      }
   }

   @Test void overlayScopeIsNeededOnlyForVisibleGeometry() {
      for (int bottom : new int[]{0, 1, 38, 76}) {
         for (int top : new int[]{0, 1, 38, 76}) {
            org.junit.jupiter.api.Assertions.assertEquals(bottom > 0 || top > 0,
               PanelBounds.hasOverlay(bottom, top, false));
            org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.hasOverlay(bottom, top, true));
         }
      }
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.hasOverlay(
         PanelBounds.scrollFadeAlpha(1F, 0F, 100),
         PanelBounds.scrollFadeAlpha(0.001F, 1F, 100), false));
   }

   @Test void contentShrinkClampsBothDisplayedSampleAndRequestedTarget() {
      assertEquals(-20.0, PanelBounds.clampScroll(-75.5, 120, 100), 0.001);
      assertEquals(-20.0, PanelBounds.clampScroll(-150, 120, 100), 0.001);
      assertEquals(0.0, PanelBounds.clampScroll(-20, 90, 100), 0.001);
      assertEquals(-10.25, PanelBounds.clampScroll(-10.25, 120, 100), 0.001);
   }

   @Test void viewportHeightChangesWithoutChangingMeasuredContent() {
      assertEquals(100, PanelBounds.viewportHeight(300, 100, false));
      assertEquals(180, PanelBounds.viewportHeight(300, 180, false));
      assertEquals(80, PanelBounds.viewportHeight(80, 180, false));
      assertEquals(300, PanelBounds.viewportHeight(300, 100, true));
      assertEquals(-120D, PanelBounds.clampScroll(-200D, 300, 180));
   }

   @Test void keyboardRevealUsesTheActualTruncatedRowPosition() {
      assertEquals(-10.75D, PanelBounds.revealRow(-10.75D, 30, 20, 20, 300, 100));
      assertEquals(-11D, PanelBounds.revealRow(-10.75D, 91, 20, 20, 300, 100));
      assertEquals(-10D, PanelBounds.revealRow(-11.75D, 30, 20, 20, 300, 100));
   }

   @Test void keyboardRevealUsesDisplayedPositionDuringScroll() {
      // The requested target may already be much farther down than the current sample.
      assertEquals(-15.0, PanelBounds.revealRow(-15, 60, 16, 20, 300, 100), 0.001);
      assertEquals(-56.0, PanelBounds.revealRow(-15, 140, 16, 20, 300, 100), 0.001);
      assertEquals(-5.0, PanelBounds.revealRow(-15, 25, 16, 20, 300, 100), 0.001);
   }
   @Test void floatingCategoryChromeUsesHalfOpenEdges() {
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsFloatingArea(10, 20, 92, 14, 10, 20));
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsFloatingArea(10, 20, 92, 14, 101.99, 33.99));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 14, 102, 20));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 14, 10, 34));
      org.junit.jupiter.api.Assertions.assertTrue(PanelBounds.containsFloatingArea(10, 20, 92, 40, 10, 34));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 40, 10, 60));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 0, 40, 10, 20));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 0, 10, 20));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 14, Double.NaN, 20));
      org.junit.jupiter.api.Assertions.assertFalse(PanelBounds.containsFloatingArea(10, 20, 92, 14, 10, Double.POSITIVE_INFINITY));
   }
}
