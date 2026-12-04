package dev.schizo.client.render;

import java.util.function.IntToDoubleFunction;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

/** Measures decoded visual glyphs without reinterpreting them as legacy formatting. */
final class FormattedTextWidth implements FormattedCharSink {
   private final IntToDoubleFunction glyphWidth;
   private float width;

   private FormattedTextWidth(IntToDoubleFunction glyphWidth) {
      this.glyphWidth = glyphWidth;
   }

   static int measure(FormattedCharSequence sequence, IntToDoubleFunction glyphWidth) {
      if (sequence == null) return 0;
      var measurement = new FormattedTextWidth(glyphWidth);
      sequence.accept(measurement);
      // Preserve the existing custom font's outward legacy padding convention.
      return (int)(measurement.width + 1F);
   }

   @Override
   public boolean accept(int index, Style style, int codePoint) {
      this.width += (float)this.glyphWidth.applyAsDouble(codePoint);
      return true;
   }
}
