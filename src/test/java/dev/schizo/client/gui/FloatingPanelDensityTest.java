package dev.schizo.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FloatingPanelDensityTest {
   @Test void defaultDensityRetainsExistingDimensions() {
      assertEquals(21, FloatingPanelDensity.headerHeight(21, 9, false));
      assertEquals(16, FloatingPanelDensity.rowHeight(7, 9, false));
      assertEquals(12, FloatingPanelDensity.headerHeight(12, 9, false));
   }

   @Test void compactSchizoDensityReducesVerticalSpaceWithoutShrinkingFont() {
      assertEquals(17, FloatingPanelDensity.headerHeight(21, 9, true));
      assertEquals(13, FloatingPanelDensity.rowHeight(7, 9, true));
      assertEquals(20, FloatingPanelDensity.headerHeight(21, 15, true));
      assertEquals(19, FloatingPanelDensity.rowHeight(7, 15, true));
   }

   @Test void compactHeadersPreserveStyleUnlessFontRequiresMoreSpace() {
      assertEquals(12, FloatingPanelDensity.headerHeight(12, 9, true));
      assertEquals(12, FloatingPanelDensity.rowHeight(3, 9, true));
      for (int style : new int[]{12, 14, 21}) {
         for (int height = 8; height <= 24; height++) {
            int normal = FloatingPanelDensity.headerHeight(style, height, false);
            int compact = FloatingPanelDensity.headerHeight(style, height, true);
            assertTrue(normal >= height + 2);
            assertTrue(compact >= height + 2);
            assertTrue(compact <= normal);
            assertEquals(Math.max(style, height + 2), normal);
            assertTrue(FloatingPanelDensity.rowHeight(7, height, true) >= height + 3);
         }
      }
      assertEquals(22, FloatingPanelDensity.headerHeight(12, 20, false));
      assertEquals(22, FloatingPanelDensity.headerHeight(12, 20, true));
   }
}
