package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FontAtlasAllocationTest {
   @Test
   void alignsPackingExtentsWithoutNarrowingOverflow() {
      assertEquals(0, FontAtlasAllocation.alignDimension(0));
      assertEquals(2, FontAtlasAllocation.alignDimension(1));
      assertEquals(46340, FontAtlasAllocation.alignDimension(46339));
      assertEquals(46340, FontAtlasAllocation.alignDimension(46340));
      for (long invalid : new long[]{-1, 46341, Integer.MAX_VALUE, Long.MAX_VALUE}) {
         assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.alignDimension(invalid));
      }
   }

   @Test
   void rejectsNonfiniteAndOversizedEstimatesBeforeNarrowing() {
      assertEquals(2, FontAtlasAllocation.estimatedDimension(0));
      assertEquals(12, FontAtlasAllocation.estimatedDimension(10.1));
      assertEquals(46340, FontAtlasAllocation.estimatedDimension(46339));
      for (double invalid : new double[]{-1, 46339.1, Double.NaN, Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY, Double.MAX_VALUE}) {
         assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.estimatedDimension(invalid));
      }
   }

   @Test
   void acceptsAlignedDimensionsWithinDeviceLimit() {
      assertDoesNotThrow(() -> FontAtlasAllocation.validate(2, 4096));
      assertDoesNotThrow(() -> FontAtlasAllocation.validate(4096, 4096));
   }

   @Test
   void rejectsDimensionsAboveDeviceLimit() {
      assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.validate(4098, 4096));
      assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.validate(2, 0));
   }

   @Test
   void rejectsInvalidMipDimensions() {
      for (int size : new int[]{Integer.MIN_VALUE, -2, 0, 1, 3, Integer.MAX_VALUE}) {
         assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.validate(size, Integer.MAX_VALUE));
      }
   }

   @Test
   void checksPixelCountWithoutIntegerOverflow() {
      assertDoesNotThrow(() -> FontAtlasAllocation.validate(46340, 65536));
      assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.validate(46342, 65536));
      assertThrows(IllegalArgumentException.class, () -> FontAtlasAllocation.validate(2147483646, Integer.MAX_VALUE));
   }
}
