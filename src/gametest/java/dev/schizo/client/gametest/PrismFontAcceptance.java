package dev.schizo.client.gametest;

import dev.schizo.client.render.FontRenderer;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Runtime assertions for PRISM's font measurement contract. */
final class PrismFontAcceptance {
   private PrismFontAcceptance() {}

   static void verifyCustomMetrics(FontRenderer renderer) {
      var atlas = renderer.getRenderer();
      FormattedCharSequence sequence = sink -> sink.accept(0, Style.EMPTY, '§')
         && sink.accept(1, Style.EMPTY, 'W')
         && sink.accept(2, Style.EMPTY, 0x1F600);
      int expected = (int)(atlas.getCharacterWidth('§') + atlas.getCharacterWidth('W')
         + atlas.getCharacterWidth(0x1F600) + 1F);
      if (renderer.getWidth(sequence) != expected)
         throw new IllegalStateException("Decoded custom text measurement differs from atlas glyph advances");
      if (renderer.getWidth((FormattedCharSequence)null) != 0)
         throw new IllegalStateException("Null sequence has a nonzero width");
      if (!FontRenderer.containsCharacter("a😀b", 0x1F600))
         throw new IllegalStateException("Supplementary glyph lookup failed");
   }

   static void verifyVanillaMetrics(FontRenderer renderer, Font vanilla) {
      Component text = Component.literal("Wide sample").withStyle(net.minecraft.ChatFormatting.BOLD);
      var sequence = text.getVisualOrderText();
      if (renderer.getWidth(sequence) != vanilla.width(sequence)
         || renderer.getWidth(text) != vanilla.width(sequence))
         throw new IllegalStateException("Styled vanilla text measurement differs from drawing backend");
   }
}
