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
      assertEquals(0xFFA855F7, ClientEmblem.PRIMARY);
      assertEquals(0xFF000000, LoadingOverlayRenderer.BACKGROUND);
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

   @Test void packagedModIconMatchesEveryCanonicalMaskPixel() throws java.io.IOException {
      String path = "/assets/schizo/textures/emblem_icon.png";
      try (var stream = ClientEmblemTest.class.getResourceAsStream(path)) {
         assertNotNull(stream, "Generated Fabric icon must be packaged as a resource");
         var image = javax.imageio.ImageIO.read(stream);
         assertNotNull(image);
         assertEquals(128, image.getWidth());
         assertEquals(128, image.getHeight());
         int left = (128 - ClientEmblem.WIDTH) / 2;
         int top = (128 - ClientEmblem.HEIGHT) / 2;
         int count = 0;
         for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
               int sx = x - left, sy = y - top;
               boolean ink = sx >= 0 && sx < ClientEmblem.WIDTH && sy >= 0
                  && sy < ClientEmblem.HEIGHT && ClientEmblem.ink(sx, sy);
               int expected = ink ? ClientEmblem.PRIMARY : 0;
               assertEquals(expected, image.getRGB(x, y));
               if (ink) count++;
            }
         }
         assertEquals(1927, count);
         image.flush();
      }
      try (var metadata = ClientEmblemTest.class.getResourceAsStream("/fabric.mod.json")) {
         assertNotNull(metadata);
         var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(
            metadata, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
         assertEquals(path.substring(1), json.get("icon").getAsString());
      }
   }
}
