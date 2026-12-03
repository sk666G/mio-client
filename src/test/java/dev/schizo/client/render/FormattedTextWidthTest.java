package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

class FormattedTextWidthTest {
   @Test
   void decodedSectionSignDoesNotConsumeFollowingGlyph() {
      FormattedCharSequence sequence = sink -> sink.accept(0, Style.EMPTY, '§')
         && sink.accept(1, Style.EMPTY, 'a') && sink.accept(2, Style.EMPTY, 'W');
      List<Integer> measured = new ArrayList<>();
      int width = FormattedTextWidth.measure(sequence, cp -> {
         measured.add(cp);
         return 2.5;
      });
      assertEquals(List.of((int)'§', (int)'a', (int)'W'), measured);
      assertEquals(8, width);
   }

   @Test
   void supplementaryGlyphIsMeasuredOnceAndFractionalAdvancesAreSummed() {
      FormattedCharSequence sequence = sink -> sink.accept(0, Style.EMPTY, 0x1F600)
         && sink.accept(2, Style.EMPTY, 'x');
      List<Integer> measured = new ArrayList<>();
      int width = FormattedTextWidth.measure(sequence, cp -> {
         measured.add(cp);
         return cp == 0x1F600 ? 3.75 : 2.25;
      });
      assertEquals(List.of(0x1F600, (int)'x'), measured);
      assertEquals(7, width);
   }

   @Test
   void nullAndEmptyMatchExistingCustomWidthConvention() {
      assertEquals(0, FormattedTextWidth.measure(null, cp -> fail("null sequence visited")));
      assertEquals(1, FormattedTextWidth.measure(sink -> true, cp -> fail("empty sequence visited")));
   }
}
