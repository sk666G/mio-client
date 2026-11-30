package dev.schizo.client.gui.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ClickGuiLayoutTest {
   @Test
   void keepsPreferredScaleWhenPanelsAlreadyFit() {
      assertEquals(1.0F, ClickGuiLayout.fitScale(1.0F, 800, 1.0D, 700), 0.0001F);
   }

   @Test
   void reducesOnlyEnoughToFitNarrowViewport() {
      assertEquals(0.5F, ClickGuiLayout.fitScale(1.0F, 400, 1.0D, 800), 0.0001F);
   }

   @Test
   void neverUpscalesPastUserPreference() {
      assertEquals(0.7F, ClickGuiLayout.fitScale(0.7F, 1200, 1.0D, 800), 0.0001F);
   }

   @Test
   void preservesInputForInvalidGeometry() {
      assertEquals(0.8F, ClickGuiLayout.fitScale(0.8F, 0, 1.0D, 800), 0.0001F);
      assertEquals(0.8F, ClickGuiLayout.fitScale(0.8F, 800, 0.0D, 800), 0.0001F);
   }

   @Test
   void defaultRowRetainsOriginalCoordinatesWhenItFits() {
      assertEquals(10, ClickGuiLayout.defaultX(10, 100, 741, 741));
      assertEquals(628, ClickGuiLayout.defaultX(628, 100, 741, 1920));
   }

   @Test
   void constrainedRowCompressesRatherThanStackingAllTrailingPanelsAtTheEdge() {
      int previous = -1;
      for (int i = 0; i < 7; i++) {
         int x = ClickGuiLayout.defaultX(10 + 103 * i, 100, 741, 320);
         org.junit.jupiter.api.Assertions.assertTrue(x > previous);
         org.junit.jupiter.api.Assertions.assertTrue(x + 100 <= 320);
         previous = x;
      }
   }

   @Test
   void impossibleOrFractionalBoundsRemainSafe() {
      assertEquals(0, ClickGuiLayout.defaultX(500, 100, 741, 80));
      assertEquals(0, ClickGuiLayout.defaultX(500, 100, 741, Double.NaN));
      assertEquals(0, ClickGuiLayout.clampCoordinate(5, -1));
      assertEquals(3, ClickGuiLayout.clampCoordinate(5, 3.9));
      assertEquals(5, ClickGuiLayout.clampCoordinate(5, 150));
      assertEquals(0, ClickGuiLayout.clampCoordinate(-2, 150));
   }
}
