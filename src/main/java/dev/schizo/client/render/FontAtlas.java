/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.schizo.client.ClientAccess;
import dev.schizo.mixin.TextureManagerAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.TextureManager;
import it.unimi.dsi.fastutil.chars.Char2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.chars.CharIterator;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Collection;
import net.minecraft.resources.Identifier;

public final class FontAtlas {
   public static final Identifier ATLAS_TEXTURE = Identifier.fromNamespaceAndPath("schizo", "textures/font.png");
   public static final String ATLAS_LABEL = ATLAS_TEXTURE.toLanguageKey();
   public static final int LAYOUT_VALUE = 4;
   public static final int SECONDARY_LAYOUT_VALUE = 1;
   public static final float LAYOUT_SCALE = 0.25F;
   private Char2ObjectOpenHashMap<Glyph> glyphs = new Char2ObjectOpenHashMap<>();
   private final AtlasTextWidthCache textWidths = new AtlasTextWidthCache(512, this::getGlyphWidth);
   private final Font font;
   private int fontHeight = -1;
   private int atlasSize = -1;
   private MipmapFontTexture uploadedTexture;
   // Once publication begins, this identity must never describe different UVs or pixels.
   private boolean publicationStarted;

   public FontAtlas(Font font) {
      this.font = font;
   }

   private static Object registeredTexture(TextureManager manager) {
      // getTexture() creates a fallback when absent; this lookup must not mutate the manager.
      return ((TextureManagerAccessor)manager).getAllTextures().get(ATLAS_TEXTURE);
   }

   boolean isActiveTexture() {
      return this.uploadedTexture != null && registeredTexture(
         ClientAccess.schizoMinecraft.getTextureManager()) == this.uploadedTexture;
   }

   public void release() {
      RenderSystem.assertOnRenderThread();
      if (this.isActiveTexture()) {
         if (AtlasTextRenderer.hasPendingGlyphs())
            throw new IllegalStateException("Cannot release an atlas with pending glyphs");
         ClientAccess.schizoMinecraft.getTextureManager().release(ATLAS_TEXTURE);
      }
      this.uploadedTexture = null;
      this.glyphs.clear();
      this.textWidths.clear();
   }

   public void buildAtlas(Collection<Character> characters) {
      this.requireUnpublished();
      buildAtlas(characters, characters.isEmpty() ? 2 : this.calculateAtlasSize(characters));
   }

   // Packing accepts an initial estimate independently of how it was calculated.
   void buildAtlas(Collection<Character> characters, int initialSize) {
      this.requireUnpublished();
      if (initialSize < 2 || initialSize % 2 != 0) {
         throw new IllegalArgumentException("Atlas estimate must be positive and mip-aligned");
      }
      if (characters.isEmpty()) {
         this.glyphs = new Char2ObjectOpenHashMap<>();
         this.textWidths.clear();
         this.fontHeight = 0;
         this.atlasSize = 2;
         return;
      }
      FontAtlasAllocation.validate(initialSize, Integer.MAX_VALUE);
      Char2ObjectOpenHashMap<Glyph> candidateGlyphs = new Char2ObjectOpenHashMap<>();
      int candidateHeight = -1;
      int candidateSize = initialSize;
      BufferedImage metricsImage = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
      Graphics2D graphics = metricsImage.createGraphics();
      try {
         graphics.setFont(this.font);
         configureGraphics(graphics);
         FontMetrics metrics = graphics.getFontMetrics();
         int rowHeight = 0;
         int cursorX = 0;
         int cursorY = 0;
         int requiredSize = candidateSize;
         for (char character : characters) {
            // Keep the same outward integer rounding, but obtain both extents from one rectangle.
            java.awt.Rectangle bounds = metrics.getStringBounds(Character.toString(character), graphics).getBounds();
            int width = FontAtlasAllocation.alignDimension((long)bounds.width + 8);
            int height = FontAtlasAllocation.alignDimension(bounds.height);
            if (cursorX + width >= candidateSize) {
               cursorX = 0;
               cursorY = FontAtlasAllocation.alignDimension((long)cursorY + rowHeight + 2);
               rowHeight = 0;
            }
            requiredSize = Math.max(requiredSize, FontAtlasAllocation.alignDimension(
               Math.max((long)cursorX + width, (long)cursorY + height)));
            Uv minUv = new Uv((float)cursorX / candidateSize, (float)cursorY / candidateSize);
            Uv maxUv = new Uv((float)(cursorX + width) / candidateSize, (float)(cursorY + height) / candidateSize);
            candidateGlyphs.put(character, new Glyph(cursorX, cursorY, width, height, minUv, maxUv));
            candidateHeight = Math.max(candidateHeight, height);
            rowHeight = Math.max(rowHeight, height);
            cursorX += width;
         }
         // The estimate uses different metrics from packing and can understate
         // the last row's extent. Preserve positions, grow the square if needed,
         // and normalize every UV against the final texture dimensions.
         if (requiredSize > candidateSize) {
            candidateSize = requiredSize;
            final int normalizedSize = candidateSize;
            candidateGlyphs.replaceAll((character, glyph) -> new Glyph(
               glyph.x, glyph.y, glyph.width, glyph.height,
               new Uv((float)glyph.x / normalizedSize, (float)glyph.y / normalizedSize),
               new Uv((float)(glyph.x + glyph.width) / normalizedSize,
                  (float)(glyph.y + glyph.height) / normalizedSize)
            ));
         }
         if ("Dialog".equals(this.font.getFamily())) {
            candidateHeight -= 2;
         }
      } finally {
         graphics.dispose();
         metricsImage.flush();
      }
      // Publish only complete geometry; failed preparation retains the previous snapshot.
      this.glyphs = candidateGlyphs;
      this.textWidths.clear();
      this.fontHeight = candidateHeight;
      this.atlasSize = candidateSize;
   }

   private int calculateAtlasSize(Collection<Character> characters) {
      double maxWidth = -1.0D;
      double maxHeight = -1.0D;
      FontRenderContext context = new FontRenderContext(new AffineTransform(), true, true);
      for (char character : characters) {
         Rectangle2D bounds = this.font.getStringBounds(Character.toString(character), context);
         maxWidth = Math.max(maxWidth, bounds.getWidth());
         maxHeight = Math.max(maxHeight, bounds.getHeight());
      }
      maxWidth += 8.0D;
      maxHeight += 4.0D;
      double width = Math.ceil(Math.sqrt(maxWidth * maxWidth * characters.size()) / maxWidth);
      double height = Math.ceil(Math.sqrt(maxHeight * maxHeight * characters.size()) / maxHeight);
      return FontAtlasAllocation.estimatedDimension(Math.max(width, height) * Math.max(maxWidth, maxHeight));
   }

   private BufferedImage createMipLevel(int mipLevel) {
      int scale = 1 << mipLevel;
      int size = Math.max(1, this.atlasSize / scale);
      BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
      Graphics2D graphics = image.createGraphics();
      try {
         Font mipFont = mipLevel == 0 ? this.font : this.font.deriveFont(this.font.getSize2D() / scale);
         graphics.setFont(mipFont);
         graphics.setColor(Color.WHITE);
         configureGraphics(graphics);
         FontMetrics metrics = graphics.getFontMetrics();
         int padding = Math.max(1, 2 / scale);
         int ascent = metrics.getAscent();
         CharIterator characters = this.glyphs.keySet().iterator();
         while (characters.hasNext()) {
            char character = characters.nextChar();
            Glyph glyph = this.glyphs.get(character);
            graphics.drawString(Character.toString(character), glyph.x / scale + padding, glyph.y / scale + ascent);
         }
      } catch (RuntimeException | Error failure) {
         image.flush();
         throw failure;
      } finally {
         graphics.dispose();
      }
      return image;
   }

   private static void configureGraphics(Graphics2D graphics) {
      graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
      graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
   }

   private void requireUnpublished() {
      if (this.publicationStarted) {
         throw new IllegalStateException("Font atlas publication has already started; prepare a new atlas");
      }
   }

   // One-way boundary, including ambiguous registration failure. Reload prepares a fresh atlas.
   void sealForPublication() {
      this.requireUnpublished();
      this.publicationStarted = true;
   }

   public void uploadTexture() {
      RenderSystem.assertOnRenderThread();
      this.requireUnpublished();
      if (AtlasTextRenderer.hasPendingGlyphs())
         throw new IllegalStateException("Cannot replace an atlas with pending glyphs");
      TextureManager manager = ClientAccess.schizoMinecraft.getTextureManager();
      FontAtlasAllocation.validate(this.atlasSize, RenderSystem.getDevice().getMaxTextureSize());
      this.sealForPublication();
      NativeImage[] mipImages = new NativeImage[2];
      MipmapFontTexture replacement;
      try {
         for (int level = 0; level < mipImages.length; level++) {
            mipImages[level] = toNativeImage(this.createMipLevel(level));
         }
         replacement = new MipmapFontTexture(() -> ATLAS_LABEL, mipImages);
      } catch (RuntimeException | Error failure) {
         for (NativeImage image : mipImages) {
            if (image != null) {
               try {
                  image.close();
               } catch (RuntimeException | Error cleanupFailure) {
                  if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
               }
            }
         }
         throw failure;
      }
      // Native images belong exclusively to the texture after construction.
      // Record the candidate before registration: register can publish before throwing.
      this.uploadedTexture = replacement;
      // Retire uploaded CPU pixels even if registration publishes the new atlas
      // and then fails while retiring its predecessor.
      TexturePublication.register(replacement, () -> registeredTexture(manager),
         texture -> manager.register(ATLAS_TEXTURE, texture), MipmapFontTexture::close,
         MipmapFontTexture::discardUploadedPixels);
   }

   static NativeImage toNativeImage(BufferedImage image) {
      NativeImage nativeImage = null;
      try {
         int width = image.getWidth();
         int height = image.getHeight();
         nativeImage = new NativeImage(NativeImage.Format.RGBA, width, height, false);
         int[] row = new int[width];
         for (int y = 0; y < height; y++) {
            image.getRGB(0, y, width, 1, row, 0, width);
            for (int x = 0; x < width; x++) {
               // NativeImage.setPixel accepts ARGB, as does BufferedImage.getRGB.
               nativeImage.setPixel(x, y, row[x]);
            }
         }
         return nativeImage;
      } catch (RuntimeException | Error failure) {
         if (nativeImage != null) {
            try {
               nativeImage.close();
            } catch (RuntimeException | Error cleanupFailure) {
               if (failure != cleanupFailure) failure.addSuppressed(cleanupFailure);
            }
         }
         throw failure;
      } finally {
         image.flush();
      }
   }

   public float drawGlyph(PoseStack poses, VertexConsumer consumer, char character, float x, float y, int argb) {
      return this.drawGlyph(poses, consumer, (int)character, x, y, argb);
   }

   public float drawGlyph(PoseStack poses, VertexConsumer consumer, int codePoint, float x, float y, int argb) {
      Glyph glyph = this.resolveGlyph(codePoint);
      if (glyph == null) {
         return 0.0F;
      }
      float z = FontRenderer.getZOffset();
      PoseStack.Pose pose = poses.last();
      float right = x + glyph.width;
      float bottom = y + glyph.height;
      consumer.addVertex(pose, x, bottom, z).setColor(argb).setUv(glyph.minimumUv.u, glyph.maximumUv.v);
      consumer.addVertex(pose, right, bottom, z).setColor(argb).setUv(glyph.maximumUv.u, glyph.maximumUv.v);
      consumer.addVertex(pose, right, y, z).setColor(argb).setUv(glyph.maximumUv.u, glyph.minimumUv.v);
      consumer.addVertex(pose, x, y, z).setColor(argb).setUv(glyph.minimumUv.u, glyph.minimumUv.v);
      return glyph.width - 8.0F;
   }

   int getTextWidth(String text) {
      return this.textWidths.width(text);
   }

   public float getGlyphWidth(char character) {
      return this.getGlyphWidth((int)character);
   }

   public float getGlyphWidth(int codePoint) {
      Glyph glyph = this.resolveGlyph(codePoint);
      return glyph == null ? 0.0F : glyph.width - 8.0F;
   }

   Glyph resolveGlyph(int codePoint) {
      Glyph glyph = Character.isBmpCodePoint(codePoint) && !Character.isSurrogate((char)codePoint)
         ? this.glyphs.get((char)codePoint) : null;
      return glyph != null ? glyph : this.glyphs.get('?');
   }

   public int getHeight() {
      return this.fontHeight;
   }

   int atlasSize() {
      return this.atlasSize;
   }

   record Uv(float u, float v) {}
   record Glyph(int x, int y, int width, int height, Uv minimumUv, Uv maximumUv) {}
}
