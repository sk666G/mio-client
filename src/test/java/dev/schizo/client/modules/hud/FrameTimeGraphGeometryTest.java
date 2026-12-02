package dev.schizo.client.modules.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FrameTimeGraphGeometryTest {
   @Test void preservesProjectionForValidSamples() {
      for (int height : new int[]{10, 32, 80}) {
         for (float ceiling : new float[]{16F, 50F, 100F}) {
            for (int sample = 0; sample <= 200; sample++) {
               float expected = 1F + (height - 2) * (1F - Math.min(sample, ceiling) / ceiling);
               assertEquals(expected, FrameTimeGraphGeometry.sampleY(sample, height, ceiling));
            }
         }
      }
   }

   @Test void malformedSamplesCannotProduceInvalidVertices() {
      assertEquals(31F, FrameTimeGraphGeometry.sampleY(-10F, 32, 50F));
      assertEquals(1F, FrameTimeGraphGeometry.sampleY(Float.NaN, 32, 50F));
      assertEquals(1F, FrameTimeGraphGeometry.sampleY(Float.POSITIVE_INFINITY, 32, 50F));
      assertEquals(1F, FrameTimeGraphGeometry.sampleY(10F, 32, 0F));
      assertEquals(1F, FrameTimeGraphGeometry.sampleY(10F, 32, Float.NaN));
      assertEquals(1F, FrameTimeGraphGeometry.sampleY(10F, 0, 50F));
   }

   @Test void partialHistoryStaysRightAlignedAfterGraphResize() {
      assertEquals(50, FrameTimeGraphGeometry.firstSampleX(100, 50));
      assertEquals(49, FrameTimeGraphGeometry.firstSampleX(100, 51));
      assertEquals(0, FrameTimeGraphGeometry.firstSampleX(100, 100));
      assertEquals(0, FrameTimeGraphGeometry.firstSampleX(50, 100));
      for (int width = 50; width <= 200; width++) {
         for (int count = 2; count <= width; count++) {
            int first = FrameTimeGraphGeometry.firstSampleX(width, count);
            assertEquals(width - 1, first + count - 1);
            assertTrue(first >= 0);
         }
      }
   }

   @Test void sequentialTraversalMatchesChronologicalRingIndex() {
      for (int capacity : new int[]{2, 50, 100, 200}) {
         for (int start = 0; start < capacity; start++) {
            int cursor = start;
            for (int i = 0; i < capacity; i++) {
               assertEquals((start + i) % capacity, cursor);
               cursor = FrameTimeGraphGeometry.nextIndex(cursor, capacity);
            }
            assertEquals(start, cursor);
         }
      }
   }
}
