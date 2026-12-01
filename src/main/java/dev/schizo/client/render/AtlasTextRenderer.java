/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import dev.schizo.client.ClientContext;
import dev.schizo.client.modules.client.FontsModule;
import dev.schizo.client.settings.options.FontsStyleChoice;
import it.unimi.dsi.fastutil.chars.Char2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.chars.CharArraySet;
import java.awt.Font;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.FormattedCharSequence;

public final class AtlasTextRenderer {
   private static final float ATLAS_SCALE = 0.25F;
   private static final Map<Character, ChatFormatting> FORMATTING_CODES = new Char2ObjectOpenHashMap<>();
   protected static final MeshBuffer glyphMesh = MeshBuffer.create();
   private static final GlyphBatchOwner<FontAtlas> glyphBatchOwner = new GlyphBatchOwner<>();
   private static final FontBuffers immediateBuffers = new FontBuffers();
   private static final MultiBufferSource bufferSource = AtlasTextRenderer::getBuffer;
   private static RenderType lastRenderType;

   static {
      for (ChatFormatting format : ChatFormatting.values()) {
         FORMATTING_CODES.put(format.getChar(), format);
      }
   }

   private final AtlasStringSplitter splitter = new AtlasStringSplitter(this);
   private final FontAtlas atlas;
   // A retained width-cache key must not retain this renderer or its atlas.
   private final Object measurementToken = new Object();
   private float cursorX;
   private float cursorY;

   public AtlasTextRenderer(FontAtlas atlas) {
      this.atlas = atlas;
   }

   private static FontsModule fonts() {
      return ClientContext.getModule(FontsModule.class);
   }

   public void flush() {
      flushPending();
   }

   static boolean hasPendingGlyphs() {
      return glyphMesh.isBuilding();
   }

   static void beginGlyphBatch(FontAtlas atlas) {
      glyphBatchOwner.reconcile(glyphMesh.isBuilding(), glyphMesh::discardPending);
      glyphBatchOwner.begin(atlas, FontAtlas::isActiveTexture,
         () -> glyphMesh.begin(Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR),
         glyphMesh::discardPending);
   }

   static void discardGlyphsAfterFailure(Throwable failure) {
      RenderFailureCleanup.suppress(failure, () -> glyphBatchOwner.discard(glyphMesh::discardPending));
   }

   static void flushPending() {
      if (glyphMesh.isBuilding()) {
         glyphBatchOwner.flush(FontAtlas::isActiveTexture, () -> {
            boolean antiAlias = fonts().antiAliasSetting.getValue();
            MeshDrawContext.setRenderType(ClientRenderTypes.font(FontAtlas.ATLAS_TEXTURE, antiAlias));
            MeshBuffer.draw(glyphMesh);
         }, glyphMesh::discardPending);
      } else {
         glyphBatchOwner.reconcile(false, glyphMesh::discardPending);
      }
      finishBuffers();
   }

   static void discardPending() {
      try {
         try {
            glyphBatchOwner.discard(glyphMesh::discardPending);
         } catch (RuntimeException | Error failure) {
            RenderFailureCleanup.suppress(failure, immediateBuffers::discardPending);
            throw failure;
         }
         immediateBuffers.discardPending();
      } finally {
         lastRenderType = null;
      }
   }

   private static final class FontBuffers extends BufferSource {
      private FontBuffers() {
         super(new ByteBufferBuilder(2048), new LinkedHashMap<>());
      }

      private void finishPending() {
         // Inspect actual engine state, not the last requested render type.
         // Keep endBatch for any remaining shared or fixed builder.
         if (this.lastSharedType != null || !this.startedBuilders.isEmpty()) {
            this.endBatch();
         }
      }

      private void discardPending() {
         this.startedBuilders.clear();
         this.lastSharedType = null;
         // This immediate source never publishes a result to its callers. Discard any
         // result left by an engine draw that failed before entering its cleanup scope.
         this.sharedBuffer.discard();
         MeshBuffer.discardUnpublishedBytes(this.sharedBuffer);
      }
   }

   public MultiBufferSource getBufferSource() {
      return sharedBufferSource();
   }

   static MultiBufferSource sharedBufferSource() {
      return bufferSource;
   }

   public AtlasStringSplitter getSplitter() {
      return this.splitter;
   }

   public int drawCentered(PoseStack poses, String text, double x, double y, int argb) {
      return this.draw(poses, text, (float)x - this.getWidth(text) / 2.0F, (float)y, argb, true);
   }

   public int getHeight() {
      return (int)(this.atlas.getHeight() * ATLAS_SCALE);
   }

   public static void finishBuffers() {
      try {
         immediateBuffers.finishPending();
      } finally {
         lastRenderType = null;
      }
   }

   public int draw(PoseStack poses, String text, float x, float y, int argb) {
      return this.draw(poses, text, x, y, argb, true);
   }

   public int draw(PoseStack poses, String text, double x, double y, int argb) {
      return this.draw(poses, text, (float)x, (float)y, argb, true);
   }

   public int draw(PoseStack poses, FormattedCharSequence sequence, float x, float y, int argb, boolean shadow) {
      this.requireActiveTexture();
      int endX;
      if (shadow) {
         endX = new FormattedTextRenderer(poses, argb, 0.25F, this.atlas)
            .draw(sequence, x + FontRenderer.getShadowOffset(), y + FontRenderer.getShadowOffset());
         endX = Math.max(endX, new FormattedTextRenderer(poses, argb, 1.0F, this.atlas).draw(sequence, x, y));
      } else {
         endX = new FormattedTextRenderer(poses, argb, 1.0F, this.atlas).draw(sequence, x, y);
      }
      return endX;
   }

   public int draw(PoseStack poses, String text, float x, float y, int argb, boolean shadow) {
      this.requireActiveTexture();
      if (!shadow) {
         return this.drawPass(poses, text, x, y, argb, false);
      }
      int shadowEnd = this.drawPass(
         poses, text, x + FontRenderer.getShadowOffset(), y + FontRenderer.getShadowOffset(), argb, true
      );
      return Math.max(shadowEnd, this.drawPass(poses, text, x, y, argb, false));
   }

   public static AtlasTextRenderer create(String fontName, int fontSize, FontsStyleChoice style, Set<FontLanguage> languages) {
      AtlasTextRenderer renderer = prepare(fontName, fontSize, style, languages);
      renderer.uploadTexture();
      return renderer;
   }

   boolean isActiveTexture() { return this.atlas.isActiveTexture(); }

   Object measurementIdentity() {
      return this.isActiveTexture() ? this.measurementToken : null;
   }

   void uploadTexture() { this.atlas.uploadTexture(); }

   private void requireActiveTexture() {
      if (!this.isActiveTexture()) throw new IllegalStateException("Cannot draw with an obsolete font atlas");
   }

   static AtlasTextRenderer prepare(String fontName, int fontSize, FontsStyleChoice style, Set<FontLanguage> languages) {
      CharArraySet characters = new CharArraySet(estimateCharacterCount(languages));
      for (FontLanguage language : languages) {
         language.getRange().addTo(characters);
      }
      int awtStyle = switch (style) {
         case PLAIN -> Font.PLAIN;
         case BOLD -> Font.BOLD;
         case ITALIC -> Font.ITALIC;
         case BOLDITALIC -> Font.BOLD | Font.ITALIC;
      };
      FontAtlas atlas = new FontAtlas(new Font(fontName, awtStyle, fontSize));
      atlas.buildAtlas(characters);
      return new AtlasTextRenderer(atlas);
   }

   private void renderString(PoseStack poses, String text, int baseColor, boolean shadowPass) {
      int color = baseColor;
      poses.pushPose();
      boolean batchStarted = false;
      try {
         poses.translate(FontRenderer.getTranslate(), FontRenderer.getShift(), 0.0F);
         poses.scale(ATLAS_SCALE, ATLAS_SCALE, 1.0F);
         boolean formattingCode = false;
         for (int offset = 0; offset < text.length();) {
            int character = text.codePointAt(offset);
            offset += Character.charCount(character);
            if (formattingCode) {
               formattingCode = false;
               ChatFormatting format = Character.isBmpCodePoint(character) ? FORMATTING_CODES.get((char)Character.toLowerCase(character)) : null;
               if (format == null || format == ChatFormatting.RESET) {
                  color = baseColor;
               } else if (format.getColor() != null) {
                  color = ColorUtils.fontFormattingColor(baseColor, format.getColor(), shadowPass);
               }
            } else if (character == '\u00a7') {
               formattingCode = true;
            } else {
               // Empty and formatting-only strings do not own glyph geometry.
               if (!batchStarted) {
                  beginGlyphBatch(this.atlas);
                  batchStarted = true;
               }
               this.cursorX += this.atlas.drawGlyph(poses, glyphMesh, character, this.cursorX, this.cursorY, color);
            }
         }
      } catch (RuntimeException | Error failure) {
         // A glyph may have emitted only part of a quad. The whole queued
         // custom batch is unsafe to submit; leave unrelated buffers intact.
         if (batchStarted) discardGlyphsAfterFailure(failure);
         RenderFailureCleanup.suppress(failure, poses::popPose);
         throw failure;
      }
      poses.popPose();
   }

   public float getCharacterWidth(char character) {
      return this.getCharacterWidth((int)character);
   }

   public float getCharacterWidth(int codePoint) {
      return this.atlas.getGlyphWidth(codePoint) * ATLAS_SCALE;
   }

   private int drawPass(PoseStack poses, String text, float x, float y, int argb, boolean shadowPass) {
      if (text == null) {
         return 0;
      }
      if (text.isEmpty()) {
         return (int)((x / ATLAS_SCALE) * ATLAS_SCALE);
      }
      if ((argb >>> 24) == 0) {
         argb |= 0xFF000000;
      }
      if (shadowPass) {
         int alpha = argb & 0xFF000000;
         argb = alpha | ((argb & 0x00FCFCFC) >>> 2);
      }
      this.cursorX = x / ATLAS_SCALE;
      this.cursorY = y / ATLAS_SCALE;
      this.renderString(poses, text, argb, shadowPass);
      return (int)(this.cursorX * ATLAS_SCALE);
   }

   public int drawWithoutShadow(PoseStack poses, String text, float x, float y, int argb) {
      return this.draw(poses, text, x, y, argb, false);
   }

   public int drawWithoutShadow(PoseStack poses, String text, double x, double y, int argb) {
      return this.draw(poses, text, (float)x, (float)y, argb, false);
   }

   private static int estimateCharacterCount(Collection<FontLanguage> languages) {
      int count = 512;
      if (languages.contains(FontLanguage.CHINESE)) {
         count += 2500;
      }
      if (languages.contains(FontLanguage.JAPANESE)) {
         count += 3000;
      }
      return count;
   }

   public int getWidth(String text) {
      if (text == null) {
         return 0;
      }
      float width = 0.0F;
      boolean formattingCode = false;
      for (int offset = 0; offset < text.length();) {
         int character = text.codePointAt(offset);
         offset += Character.charCount(character);
         if (formattingCode) {
            formattingCode = false;
         } else if (character == '\u00a7') {
            formattingCode = true;
         } else {
            width += this.atlas.getGlyphWidth(character);
         }
      }
      return (int)(width * ATLAS_SCALE + 1.0F);
   }

   public int drawCenteredWithoutShadow(PoseStack poses, String text, double x, double y, int argb) {
      return this.draw(poses, text, (float)x - this.getWidth(text) / 2.0F, (float)y, argb, false);
   }

   private static VertexConsumer getBuffer(RenderType renderType) {
      if (lastRenderType != null && lastRenderType != renderType) {
         GuiDrawUtils.flush();
      }
      VertexConsumer consumer = immediateBuffers.getBuffer(renderType);
      lastRenderType = renderType;
      return consumer;
   }
}
