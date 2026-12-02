package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class FontFormattingColorTest {
   @Test
   void packedAlphaMatchesAllocatedColorIncludingClamping() {
      for (int rgb : new int[]{0, 0xFFFFFF, 0xA01234, 0x0102FE}) {
         for (int originalAlpha : new int[]{0, 1, 128, 255}) {
            var color = new java.awt.Color((originalAlpha << 24) | rgb, true);
            for (int alpha = -1; alpha <= 256; alpha++) {
               assertEquals(ColorUtils.withAlpha(color, alpha).getRGB(), ColorUtils.withAlphaArgb(color, alpha));
            }
            assertEquals(ColorUtils.withAlpha(color, Integer.MIN_VALUE).getRGB(),
               ColorUtils.withAlphaArgb(color, Integer.MIN_VALUE));
            assertEquals(ColorUtils.withAlpha(color, Integer.MAX_VALUE).getRGB(),
               ColorUtils.withAlphaArgb(color, Integer.MAX_VALUE));
         }
      }
   }

   @Test
   void scaledGradientOpacityMatchesLegacyAcrossAllAlphaValues() {
      for (int alpha = 0; alpha <= 255; alpha++) {
         for (int rgb : new int[]{0, 0xFFFFFF, 0xA855F7, 0x0102FE}) {
            var color = new java.awt.Color(alpha << 24 | rgb, true);
            for (float scale : new float[]{0F, 0.1F, 0.5F, 1F}) {
               var legacy = ColorUtils.withAlpha(color, color.getAlpha() / 255.0F * scale);
               int packed = ColorUtils.scaledAlphaArgb(color, scale);
               assertEquals(legacy.getRGB(), packed);
               assertEquals(ColorUtils.toArgb(legacy, 0), packed & 0x00FFFFFF);
            }
         }
      }
   }

   @Test
   void packedAnimationBlendMatchesExistingColorInterpolation() {
      var colors = new java.awt.Color[]{
         new java.awt.Color(168, 85, 247), new java.awt.Color(58, 60, 69, 240),
         new java.awt.Color(0, 0, 0, 0), new java.awt.Color(255, 255, 255, 255),
         new java.awt.Color(3, 137, 251, 17)
      };
      for (var first : colors) {
         for (var second : colors) {
            for (int step = 0; step <= 1024; step++) {
               float p = step / 1024F;
               assertEquals(ColorUtils.blend(first, second, p).getRGB(),
                  ColorUtils.blendArgb(first, second, p));
            }
         }
      }
      assertEquals(colors[1].getRGB(), ColorUtils.blendArgb(colors[0], colors[1], Float.NaN));
      assertEquals(colors[1].getRGB(), ColorUtils.blendArgb(colors[0], colors[1], -1F));
      assertEquals(colors[0].getRGB(), ColorUtils.blendArgb(colors[0], colors[1], 2F));
   }

   @Test
   void formattingPreservesEveryOpacityValue() {
      for (int alpha = 0; alpha <= 255; alpha++) {
         int base = (alpha << 24) | 0x00112233;
         assertEquals((alpha << 24) | 0x00FFAA55,
            ColorUtils.fontFormattingColor(base, 0x00FFAA55, false));
         assertEquals((alpha << 24) | 0x003F2A15,
            ColorUtils.fontFormattingColor(base, 0x00FFAA55, true));
      }
   }

   @Test
   void formattedGlyphColorMatchesUncachedFormulaAcrossStyleRuns() {
      var plain = net.minecraft.network.chat.Style.EMPTY;
      var red = plain.withColor(0xFF2244);
      var black = plain.withColor(0);
      var sameColorNewStyle = red.withBold(true);
      var sequence = java.util.List.of(plain, plain, red, red, sameColorNewStyle,
         black, black, plain, red, plain);
      for (int alpha = 0; alpha <= 255; alpha++) {
         int base = (alpha << 24) | 0x00112233;
         for (float brightness : new float[]{0.25F, 1F}) {
            var renderer = new FormattedTextRenderer(null, base, brightness, null);
            int multiplier = (int)(brightness * 255F);
            for (var style : sequence) {
               int expected = style.getColor() == null ? base
                  : net.minecraft.util.ARGB.color(alpha, style.getColor().getValue());
               if (multiplier != 255) {
                  expected = ColorUtils.modulateRgb(expected, multiplier, multiplier, multiplier);
               }
               assertEquals(expected, renderer.colorForStyle(style));
            }
         }
      }
   }

   @Test
   void emptyFormattedSequenceRequiresNoPoseOrGlyphBatch() {
      var renderer = new FormattedTextRenderer(null, 0xFFFFFFFF, 1F, null);
      assertEquals(12, renderer.draw(sink -> true, 12.5F, 3F));
      assertEquals(-2, renderer.draw(sink -> true, -2.5F, 4F));
      assertEquals(0, renderer.draw(null, 12.5F, 3F));
      var failure = new IllegalStateException("before first glyph");
      org.junit.jupiter.api.Assertions.assertSame(failure,
         org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
            () -> renderer.draw(sink -> { throw failure; }, 0F, 0F)));
   }

   @Test
   void transparentOrMissingQueuedChatNeverTouchesRenderingBackend() {
      net.minecraft.util.FormattedCharSequence unexpected = sink -> {
         throw new AssertionError("Invisible chat was traversed");
      };
      for (boolean shadow : new boolean[]{false, true}) {
         FontRenderer.INSTANCE.drawQueuedChat(null, unexpected, 0F, 0F, 0x00112233, shadow);
         FontRenderer.INSTANCE.drawQueuedChat(null, null, 0F, 0F, 0xFFFFFFFF, shadow);
      }
   }

   @Test
   void formattingCannotOverrideAlphaEvenWithAnArgbInput() {
      assertEquals(0x80445566, ColorUtils.fontFormattingColor(0x80112233, 0xFF445566, false));
      assertEquals(0x80000000, ColorUtils.fontFormattingColor(0x80112233, 0, true));
      assertEquals(0xFF3F3F3F, ColorUtils.fontFormattingColor(0xFFFFFFFF, 0xFFFFFF, true));
   }
}
