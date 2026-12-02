package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegistrySetRowGeometryTest {
   @Test void visibleCountNeverOverlapsTheLabelOrRightInset() {
      for (int width = 1; width <= 240; width++) {
         for (int count = 1; count <= 200; count++) {
            float label = RegistrySetRowGeometry.labelWidth(width, count);
            assertTrue(label >= 0);
            if (RegistrySetRowGeometry.showCount(width, count)) {
               assertTrue(width - 7 - count >= 6);
               if (label > 0) assertTrue(6 + label + 6 <= width - 7 - count);
            } else {
               assertEquals(Math.max(0, width - 13), label, 0F);
            }
         }
      }
   }

   @Test void absentOrInvalidCountsReleaseTheirReservedSpace() {
      assertEquals(87F, RegistrySetRowGeometry.labelWidth(100F, Float.NaN));
      assertEquals(87F, RegistrySetRowGeometry.labelWidth(100F, Float.POSITIVE_INFINITY));
      assertEquals(87F, RegistrySetRowGeometry.labelWidth(100F, 100F));
      assertEquals(61F, RegistrySetRowGeometry.labelWidth(100F, 20F));
      assertFalse(RegistrySetRowGeometry.showCount(100F, 0F));
      assertFalse(RegistrySetRowGeometry.showCount(Float.NaN, 20F));
      assertEquals(0F, RegistrySetRowGeometry.labelWidth(Float.NaN, 20F));
   }
}
