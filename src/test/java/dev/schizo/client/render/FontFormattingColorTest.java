package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class FontFormattingColorTest {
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
