package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClientEmblemTest {
   @Test void packagedLogoUsesUploadedRasterWithAlphaAndOriginalColors() throws Exception {
      try (var stream = ClientEmblemTest.class.getResourceAsStream(ClientEmblem.RESOURCE)) {
         assertNotNull(stream);
         byte[] bytes = stream.readAllBytes();
         assertEquals("88081e52f41d03c276d6b84e4df831b69e907a80c517b6177753ae818e330971",
            java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
         var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
         assertNotNull(image);
         assertEquals(ClientEmblem.WIDTH, image.getWidth());
         assertEquals(ClientEmblem.HEIGHT, image.getHeight());
         assertTrue(image.getColorModel().hasAlpha());
         assertEquals(0, image.getRGB(0, 0) >>> 24);
         assertEquals(0, image.getRGB(image.getWidth()-1, image.getHeight()-1) >>> 24);
         assertEquals(0xFFA855F7, ClientEmblem.PRIMARY);
         assertEquals(0xFF000000, LoadingOverlayRenderer.BACKGROUND);
         assertEquals(0xFFFF0000, LoadingOverlayRenderer.EMBLEM_TINT);
         image.flush();
      }
   }

   @Test void loadingRasterUsesTheSuppliedRedImageWithTransparentBackground() throws Exception {
      try (var stream = ClientEmblemTest.class.getResourceAsStream(ClientEmblem.LOADING_RESOURCE)) {
         assertNotNull(stream);
         byte[] bytes = stream.readAllBytes();
         assertEquals("2f1d579900476a60ddffc60a40fc3bebd874e83b87251b944cb08f26d9c75c9d",
            java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
         var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
         assertNotNull(image);
         assertEquals(ClientEmblem.WIDTH, image.getWidth());
         assertEquals(ClientEmblem.HEIGHT, image.getHeight());
         assertEquals(0, image.getRGB(0, 0) >>> 24);
         int opaque = 0;
         for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
               int argb = image.getRGB(x, y);
               if ((argb >>> 24) != 0) assertEquals(0xFF0000, argb & 0xFFFFFF);
               if ((argb >>> 24) == 255) opaque++;
            }
         }
         assertTrue(opaque > 1000);
         image.flush();
      }
   }

   @Test void loadingBarUsesPinkAndBoundedOpacity() {
      assertEquals(0xFFFF66C4, LoadingOverlayRenderer.BAR_COLOR);
      assertEquals(0x80FF66C4, LoadingOverlayRenderer.withOpacity(LoadingOverlayRenderer.BAR_COLOR, 0.5F));
      assertEquals(0x00FF66C4, LoadingOverlayRenderer.withOpacity(LoadingOverlayRenderer.BAR_COLOR, Float.NaN));
      assertEquals(0xFFFF66C4, LoadingOverlayRenderer.withOpacity(LoadingOverlayRenderer.BAR_COLOR, 2F));
   }

   @Test void loadingEmblemFitsSmallAndLargeViewports() {
      assertEquals(1, LoadingOverlayRenderer.emblemHeight(1, 1));
      assertEquals(30, LoadingOverlayRenderer.emblemHeight(300, 90));
      assertEquals(160, LoadingOverlayRenderer.emblemHeight(1920, 1080));
      assertEquals(ClientEmblem.WIDTH, ClientEmblem.widthForHeight(ClientEmblem.HEIGHT));
      assertEquals(155, ClientEmblem.widthForHeight(160));
   }

   @Test void callerColorsOnlyAffectOpacity() {
      assertEquals(0xFFFFFFFF, ClientEmblem.textureColor(ClientEmblem.PRIMARY));
      assertEquals(0x80FFFFFF, ClientEmblem.textureColor(0x80000000));
      assertEquals(0x00FFFFFF, ClientEmblem.textureColor(0));
   }

   @Test void packagedModIconIsResampledFromTheSameImage() throws Exception {
      String path = "/assets/schizo/textures/emblem_icon.png";
      try (var stream = ClientEmblemTest.class.getResourceAsStream(path);
           var sourceStream = ClientEmblemTest.class.getResourceAsStream(ClientEmblem.RESOURCE)) {
         assertNotNull(stream);
         assertNotNull(sourceStream);
         var image = javax.imageio.ImageIO.read(stream);
         var source = javax.imageio.ImageIO.read(sourceStream);
         assertEquals(128, image.getWidth());
         assertEquals(128, image.getHeight());
         var expected = new java.awt.image.BufferedImage(128, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
         var graphics = expected.createGraphics();
         try {
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
               java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int width = ClientEmblem.widthForHeight(128);
            graphics.drawImage(source, (128-width)/2, 0, width, 128, null);
         } finally {
            graphics.dispose();
         }
         assertArrayEquals(expected.getRGB(0, 0, 128, 128, null, 0, 128),
            image.getRGB(0, 0, 128, 128, null, 0, 128));
         expected.flush();
         image.flush();
         source.flush();
      }
      try (var metadata = ClientEmblemTest.class.getResourceAsStream("/fabric.mod.json")) {
         assertNotNull(metadata);
         var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(
            metadata, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
         assertEquals(path.substring(1), json.get("icon").getAsString());
      }
   }
}
