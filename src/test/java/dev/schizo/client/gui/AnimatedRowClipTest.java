package dev.schizo.client.gui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimatedRowClipTest {
   @Test void rowsRequirePositiveVisibleIntersection() {
      assertTrue(AnimatedRowClip.intersects(10, 20, 20, 50));
      assertFalse(AnimatedRowClip.intersects(10, 10, 20, 50));
      assertFalse(AnimatedRowClip.intersects(50, 20, 20, 50));
      assertFalse(AnimatedRowClip.intersects(25, 0, 20, 50));
      assertFalse(AnimatedRowClip.intersects(25, 20, 30, 30));
   }

   @Test void renderCullingRetainsPartiallyVisibleRowsAndShadowBleed() {
      assertTrue(AnimatedRowClip.outsideWithBleed(0, 10, 20, 50, 2));
      assertTrue(AnimatedRowClip.outsideWithBleed(8, 10, 20, 50, 2));
      assertFalse(AnimatedRowClip.outsideWithBleed(9, 10, 20, 50, 2));
      assertFalse(AnimatedRowClip.outsideWithBleed(51, 10, 20, 50, 2));
      assertTrue(AnimatedRowClip.outsideWithBleed(52, 10, 20, 50, 2));
      assertFalse(AnimatedRowClip.outsideWithBleed(10, 20, 20, 50, 2));
      assertTrue(AnimatedRowClip.outsideWithBleed(25, 0, 20, 50, 2));
      assertTrue(AnimatedRowClip.outsideWithBleed(25, 10, 30, 30, 2));
   }

   @Test void pressesRespectPanelAndAnimatedBodyClip() {
      assertTrue(AnimatedRowClip.contains(5, 20, 0, 100, 10, 30, 20, 35));
      assertFalse(AnimatedRowClip.contains(5, 19.9, 0, 100, 10, 30, 20, 35));
      assertFalse(AnimatedRowClip.contains(5, 35, 0, 100, 10, 30, 20, 35));
      assertFalse(AnimatedRowClip.contains(100, 25, 0, 100, 10, 30, 20, 35));
      assertFalse(AnimatedRowClip.contains(5, 25, 0, 0, 10, 30, 20, 35));
      assertFalse(AnimatedRowClip.contains(Double.NaN, 25, 0, 100, 10, 30, 20, 35));
   }

   @Test void adjacentBodiesCannotBothOwnTheSameBoundary() {
      assertFalse(AnimatedRowClip.contains(5, 40, 0, 100, 20, 20, 0, 100));
      assertTrue(AnimatedRowClip.contains(5, 40, 0, 100, 40, 20, 0, 100));
   }
}
