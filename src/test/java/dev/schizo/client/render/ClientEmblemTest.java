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
}
