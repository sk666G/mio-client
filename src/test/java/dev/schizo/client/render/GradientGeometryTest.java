package dev.schizo.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GradientGeometryTest {
   @Test
   void hueWheelHasSixEqualIntervals() {
      for (int index = 0; index < 7; index++) {
         assertEquals(index * 16.0F, GradientGeometry.stopOffset(96.0F, index, 7), 0.00001F);
      }
   }

   @Test
   void fractionalWidthsStayContiguousAndReachExactEnd() {
      for (int count = 2; count <= 16; count++) {
         for (float width : new float[]{0.0F, 1.0F, 13.25F, 83.5F, 101.0F}) {
            float previous = GradientGeometry.stopOffset(width, 0, count);
            assertEquals(0.0F, previous);
            for (int index = 1; index < count; index++) {
               float current = GradientGeometry.stopOffset(width, index, count);
               assertEquals(width / (count - 1), current - previous, 0.00002F);
               previous = current;
            }
            assertEquals(width, previous);
         }
      }
   }

   @Test
   void rejectsInvalidStops() {
      assertThrows(IllegalArgumentException.class, () -> GradientGeometry.stopOffset(10, 0, 1));
      assertThrows(IllegalArgumentException.class, () -> GradientGeometry.stopOffset(10, -1, 2));
      assertThrows(IllegalArgumentException.class, () -> GradientGeometry.stopOffset(10, 2, 2));
   }
}
