package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClientEmblemTest {
   @Test void maskPreservesSourceSilhouetteAndTransparentBackground() {
      int ink = 0;
      for (int y = 0; y < ClientEmblem.HEIGHT; y++)
         for (int x = 0; x < ClientEmblem.WIDTH; x++)
            if (ClientEmblem.ink(x, y)) ink++;
      assertEquals(1927, ink);
      assertFalse(ClientEmblem.ink(0, 0));
      assertFalse(ClientEmblem.ink(95, 100));
      assertEquals(0xFFFF0000, ClientEmblem.RED);
      assertEquals(0xFF260B40, LoadingOverlayRenderer.BACKGROUND);
   }

   @Test void loadingEmblemFitsSmallAndLargeViewports() {
      assertEquals(1, LoadingOverlayRenderer.emblemHeight(1, 1));
      assertEquals(30, LoadingOverlayRenderer.emblemHeight(300, 90));
      assertEquals(160, LoadingOverlayRenderer.emblemHeight(1920, 1080));
      assertEquals(96, ClientEmblem.widthForHeight(101));
   }
   @Test void cachedRunsPreserveSourceCoverageAndStayInsideViewport() {
      var runs = ClientEmblem.runs(ClientEmblem.HEIGHT);
      assertSame(runs, ClientEmblem.runs(ClientEmblem.HEIGHT));
      assertEquals(1927, runs.stream().mapToInt(run -> run.end() - run.start()).sum());
      for (var run : runs) {
         assertTrue(run.start() >= 0 && run.end() <= ClientEmblem.WIDTH);
         assertTrue(run.y() >= 0 && run.y() < ClientEmblem.HEIGHT);
         for (int x = run.start(); x < run.end(); x++) assertTrue(ClientEmblem.ink(x, run.y()));
      }
      assertThrows(UnsupportedOperationException.class, () -> runs.clear());
      assertTrue(ClientEmblem.runs(0).isEmpty());
   }

   @Test void cacheEvictionDoesNotChangeGeometry() {
      var original = ClientEmblem.runs(27);
      for (int height = 30; height < 40; height++) ClientEmblem.runs(height);
      var restored = ClientEmblem.runs(27);
      assertNotSame(original, restored);
      assertEquals(original, restored);
   }
}
