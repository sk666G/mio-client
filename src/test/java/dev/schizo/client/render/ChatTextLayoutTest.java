package dev.schizo.client.render;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatTextLayoutTest {
   @Test void plainLeftAlignedTextDoesNotMeasureGlyphs() {
      FormattedCharSequence text = sink -> true;
      assertEquals(0F, FontActiveTextCollector.layoutWidth(TextAlignment.LEFT, false, text,
         ignored -> { throw new AssertionError("Unnecessary glyph measurement"); }));
   }

   @Test void otherAlignmentsAndInteractiveTextRetainRealWidths() {
      FormattedCharSequence text = sink -> true;
      var calls = new AtomicInteger();
      ToDoubleFunction<FormattedCharSequence> measure = value -> {
         assertSame(text, value);
         calls.incrementAndGet();
         return 32.5D;
      };
      for (TextAlignment alignment : new TextAlignment[]{TextAlignment.CENTER, TextAlignment.RIGHT}) {
         assertEquals(32.5F, FontActiveTextCollector.layoutWidth(alignment, false, text, measure));
         assertEquals(32.5F, FontActiveTextCollector.layoutWidth(alignment, true, text, measure));
      }
      assertEquals(32.5F, FontActiveTextCollector.layoutWidth(TextAlignment.LEFT, true, text, measure));
      assertEquals(5, calls.get());
   }
}
