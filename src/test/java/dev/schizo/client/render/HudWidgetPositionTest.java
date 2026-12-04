package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HudWidgetPositionTest {
   @Test
   void preservesPositionsThatAlreadyFit() {
      assertEquals(120.0F, HudWidgetPosition.clampToViewport(120.0F, 800.0F, 100.0F));
   }

   @Test
   void clampsBothViewportEdges() {
      assertEquals(0.0F, HudWidgetPosition.clampToViewport(-25.0F, 800.0F, 100.0F));
      assertEquals(700.0F, HudWidgetPosition.clampToViewport(950.0F, 800.0F, 100.0F));
   }

   @Test
   void pinsAnOversizedWidgetToTheLeadingEdge() {
      assertEquals(0.0F, HudWidgetPosition.clampToViewport(30.0F, 80.0F, 120.0F));
   }

   @Test
   void normalizesTheClampedCoordinate() {
      assertEquals(0.875F, HudWidgetPosition.toNormalizedPosition(950.0F, 800.0F, 100.0F), 0.000001F);
   }

   @Test
   void safelyHandlesInvalidViewportAndNanPositions() {
      assertEquals(0.0F, HudWidgetPosition.clampToViewport(10.0F, 0.0F, 5.0F));
      assertEquals(0.0F, HudWidgetPosition.clampToViewport(Float.NaN, 800.0F, 100.0F));
      assertEquals(0.0F, HudWidgetPosition.toNormalizedPosition(10.0F, Float.NaN, 5.0F));
   }

   @Test
   void sampledContentAlignmentRetainsExistingGeometry() {
      for (float x : new float[]{0F, 13.25F, 500.5F}) {
         for (float width : new float[]{0F, 40F, 153.75F}) {
            for (float content : new float[]{0F, 11.5F, 200F}) {
               assertEquals(x, HudWidgetPosition.contentX(x, width, content, false, 1));
               assertEquals(x + width - content, HudWidgetPosition.contentX(x, width, content, false, -1));
               float center = x + width / 2F - content / 2F;
               assertEquals(center, HudWidgetPosition.contentX(x, width, content, true, 1));
               assertEquals(center, HudWidgetPosition.contentX(x, width, content, true, -1));
            }
         }
      }
   }

   @Test
   void stackReservesSpaceBeforeApplyingMargins() {
      assertEquals(20F, HudWidgetPosition.stackEdge(100F, 60F, 20F, false));
      assertEquals(80F, HudWidgetPosition.stackEdge(100F, 60F, 20F, true));
      assertEquals(5F, HudWidgetPosition.stackEdge(100F, 95F, 20F, false));
      assertEquals(95F, HudWidgetPosition.stackEdge(100F, 95F, 20F, true));
      assertEquals(0F, HudWidgetPosition.stackEdge(100F, 120F, 20F, false));
      assertEquals(100F, HudWidgetPosition.stackEdge(100F, 120F, 20F, true));
   }

   @Test
   void stackHandlesHiddenAndInvalidGeometry() {
      assertEquals(0F, HudWidgetPosition.stackExtent(Float.NaN));
      assertEquals(0F, HudWidgetPosition.stackExtent(-5F));
      assertEquals(0F, HudWidgetPosition.stackExtent(0F));
      assertEquals(12.5F, HudWidgetPosition.stackExtent(12.5F));
      assertEquals(0F, HudWidgetPosition.stackEdge(0F, 20F, 2F, true));
      assertEquals(100F, HudWidgetPosition.stackEdge(100F, Float.POSITIVE_INFINITY, 2F, true));
   }

   @Test
   void changingRowHeightKeepsAStackThatFitsInsideTheViewport() {
      // The first row used to reserve an inset even when the last row
      // subsequently clamped upward and overlapped its predecessor.
      float[] heights = {40F, 35F, 20F};
      float total = 95F;
      for (boolean bottom : new boolean[]{false, true}) {
         float cursor = HudWidgetPosition.stackEdge(100F, total, 15F, bottom);
         for (float height : heights) {
            float y = bottom ? cursor - height : cursor;
            assertEquals(y, HudWidgetPosition.clampToViewport(y, 100F, height));
            cursor += bottom ? -height : height;
         }
      }
   }

   @Test
   void parallaxPreservesACommonViewportSafeTranslation() {
      assertEquals(2D, HudWidgetPosition.clampTranslation(2D, 100F, 5F, 90F));
      assertEquals(5D, HudWidgetPosition.clampTranslation(20D, 100F, 5F, 90F));
      assertEquals(-5D, HudWidgetPosition.clampTranslation(-20D, 100F, 5F, 90F));
      assertEquals(0D, HudWidgetPosition.clampTranslation(2D, 100F, 0F, 100F));
      assertEquals(0D, HudWidgetPosition.clampTranslation(-2D, 100F, 0F, 110F));
      assertEquals(0D, HudWidgetPosition.clampTranslation(Double.NaN, 100F, 5F, 90F));
   }

   @Test
   void treatsInvalidWidgetDimensionsAsViewportSized() {
      assertEquals(0.0F, HudWidgetPosition.clampToViewport(100.0F, 800.0F, Float.NaN));
   }
}
