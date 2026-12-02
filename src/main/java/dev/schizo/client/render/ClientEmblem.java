package dev.schizo.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.schizo.mixin.TextureManagerAccessor;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

/** Uploaded purple G image, not a reconstructed silhouette or font glyph. */
public final class ClientEmblem {
   public static final int WIDTH = 186;
   public static final int HEIGHT = 192;
   public static final int PRIMARY = 0xFFA855F7;
   @Deprecated public static final int RED = PRIMARY;
   public static final String RESOURCE = "/assets/schizo/textures/gui/branding/purple_g.png";
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("schizo", "textures/gui/branding/purple_g.png");
   public static final String LOADING_RESOURCE = "/assets/schizo/textures/gui/branding/red_g.png";
   private static final Identifier LOADING_TEXTURE = Identifier.fromNamespaceAndPath("schizo", "textures/gui/branding/red_g.png");

   private ClientEmblem() {}

   private static final class Quad {
      static final MeshBuffer BUFFER = MeshBuffer.create(1024)
         .setFormat(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
   }

   // Load directly from the bundled resource so the first loading overlay does
   // not depend on completion of Minecraft's initial resource-pack reload.
   private static Object registered(TextureManager manager, Identifier id) {
      return ((TextureManagerAccessor)manager).getAllTextures().get(id);
   }

   private static void ensureTexture() {
      ensureTexture(TEXTURE, RESOURCE);
   }

   private static void ensureTexture(Identifier id, String resource) {
      RenderSystem.assertOnRenderThread();
      TextureManager manager = Minecraft.getInstance().getTextureManager();
      if (registered(manager, id) instanceof MipmapFontTexture) return;
      NativeImage pixels;
      try (var stream = ClientEmblem.class.getResourceAsStream(resource)) {
         if (stream == null) throw new IOException("Missing " + resource);
         pixels = NativeImage.read(stream);
      } catch (IOException failure) {
         throw new IllegalStateException("Could not decode bundled client logo", failure);
      }
      if (pixels.getWidth() != WIDTH || pixels.getHeight() != HEIGHT) {
         pixels.close();
         throw new IllegalStateException("Unexpected bundled client logo dimensions");
      }
      MipmapFontTexture texture;
      try {
         texture = new MipmapFontTexture(() -> "schizo uploaded client logo", new NativeImage[]{pixels});
      } catch (RuntimeException | Error failure) {
         try { pixels.close(); } catch (RuntimeException | Error cleanup) {
            if (cleanup != failure) failure.addSuppressed(cleanup);
         }
         throw failure;
      }
      TexturePublication.register(texture, () -> registered(manager, id),
         replacement -> manager.register(id, replacement), MipmapFontTexture::close,
         MipmapFontTexture::discardUploadedPixels);
   }

   /** Honor existing callers' opacity without tinting the uploaded purple pixels. */
   static int textureColor(int color) {
      return color | 0x00FFFFFF;
   }

   public static void draw(PoseStack poses, float left, float top, int height, int color) {
      if (height <= 0 || (color >>> 24) == 0) return;
      ensureTexture();
      GuiDrawUtils.flush();
      var buffer = Quad.BUFFER;
      var matrix = poses.last().pose();
      float right = left + widthForHeight(height), bottom = top + height;
      int tint = textureColor(color);
      try {
         buffer.addVertex(matrix, left, top, 0).setUv(0, 0).setColor(tint);
         buffer.addVertex(matrix, left, bottom, 0).setUv(0, 1).setColor(tint);
         buffer.addVertex(matrix, right, bottom, 0).setUv(1, 1).setColor(tint);
         buffer.addVertex(matrix, right, top, 0).setUv(1, 0).setColor(tint);
         buffer.draw(ClientRenderTypes.image(TEXTURE, true));
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, buffer::discardPending);
         throw failure;
      }
   }

   public static void draw(GuiGraphics graphics, int left, int top, int height, int color) {
      drawTinted(graphics, left, top, height, textureColor(color));
   }

   /** Explicit tint for loading branding; standard emblem callers preserve original colors. */
   static void drawTinted(GuiGraphics graphics, int left, int top, int height, int tint) {
      if (height <= 0 || (tint >>> 24) == 0) return;
      ensureTexture();
      graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, left, top, 0F, 0F,
         widthForHeight(height), height, WIDTH, HEIGHT, WIDTH, HEIGHT, tint);
   }

   /** The supplied red raster, separate from the existing HUD and menu emblem. */
   static void drawLoading(GuiGraphics graphics, int left, int top, int height, int color) {
      if (height <= 0 || (color >>> 24) == 0) return;
      ensureTexture(LOADING_TEXTURE, LOADING_RESOURCE);
      graphics.blit(RenderPipelines.GUI_TEXTURED, LOADING_TEXTURE, left, top, 0F, 0F,
         widthForHeight(height), height, WIDTH, HEIGHT, WIDTH, HEIGHT, textureColor(color));
   }

   public static int widthForHeight(int height) {
      return Math.max(1, Math.round(height * WIDTH / (float)HEIGHT));
   }
}
