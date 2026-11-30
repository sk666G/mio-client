package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TextEditorGeometryTest {
   private static final java.util.function.ToDoubleFunction<String> MEASURE =
      text -> text.codePointCount(0, text.length()) * 10;

   @Test void caretMappingUsesMeasuredMidpointsAndWholeCodePoints() {
      String text = "a😀b";
      assertEquals(0, TextEditorGeometry.caretAt(text, 4, MEASURE));
      assertEquals(1, TextEditorGeometry.caretAt(text, 6, MEASURE));
      assertEquals(1, TextEditorGeometry.caretAt(text, 14, MEASURE));
      assertEquals(3, TextEditorGeometry.caretAt(text, 15, MEASURE));
      assertEquals(4, TextEditorGeometry.caretAt(text, 100, MEASURE));
   }

   @Test void scrollingKeepsCaretInViewportAndClampsAfterDeletion() {
      assertEquals(60F, TextEditorGeometry.scroll(0, 100, 100, 40));
      assertEquals(60F, TextEditorGeometry.scroll(60, 75, 100, 40));
      assertEquals(10F, TextEditorGeometry.scroll(60, 10, 100, 40));
      assertEquals(0F, TextEditorGeometry.scroll(60, 10, 20, 40));
      assertEquals(0F, TextEditorGeometry.scroll(60, 10, 100, 0));
   }
}
