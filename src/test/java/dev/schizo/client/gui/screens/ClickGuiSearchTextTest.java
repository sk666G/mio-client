package dev.schizo.client.gui.screens;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ClickGuiSearchTextTest {
   @Test
   void completesTheFullPrefixInsteadOfTheCaretPosition() {
      assertEquals("Panel", ClickGuiSearchText.completionSuffix("ExamplePanel", "Example"));
      assertEquals("plePanel", ClickGuiSearchText.completionSuffix("ExamplePanel", "Exam"));
   }

   @Test
   void preservesTheOriginalCapitalizationOfTheSuffix() {
      assertEquals("Panel", ClickGuiSearchText.completionSuffix("ExamplePanel", "EXAMPLE"));
      assertEquals("", ClickGuiSearchText.completionSuffix("ExamplePanel", "examplepanel"));
   }

   @Test
   void rejectsUnrelatedEmptyAndOverlongQueries() {
      assertNull(ClickGuiSearchText.completionSuffix("ExamplePanel", "Panel"));
      assertNull(ClickGuiSearchText.completionSuffix("ExamplePanel", ""));
      assertNull(ClickGuiSearchText.completionSuffix("ExamplePanel", "ExamplePanels"));
   }

   @Test
   void handlesSelectionInBothDirections() {
      assertEquals(new ClickGuiSearchText.Selection(2, 5, 5), ClickGuiSearchText.selection(8, 5, 2));
      assertEquals(new ClickGuiSearchText.Selection(2, 5, 2), ClickGuiSearchText.selection(8, 2, 5));
   }

   @Test
   void clampsSelectionToTheActualText() {
      assertEquals(new ClickGuiSearchText.Selection(0, 8, 8), ClickGuiSearchText.selection(8, 99, -3));
      assertEquals(new ClickGuiSearchText.Selection(0, 0, 0), ClickGuiSearchText.selection(0, 10, -1));
      assertEquals(new ClickGuiSearchText.Selection(3, 3, 3), ClickGuiSearchText.selection(8, 3, 3));
   }
   @Test
   void keepsCaretVisibleWithoutSplittingSupplementaryCharacters() {
      java.util.function.ToDoubleFunction<String> measure = s -> s.codePointCount(0, s.length()) * 10;
      var window = ClickGuiSearchText.window("ab😀cd", 6, 30, measure);
      assertEquals(new ClickGuiSearchText.Window(2, 6, "😀cd"), window);
      assertEquals(2, ClickGuiSearchText.boundary("ab😀cd", 3));
      assertEquals(new ClickGuiSearchText.Window(2, 2, ""),
         ClickGuiSearchText.window("ab😀cd", 3, 0, measure));
   }

   @Test
   void resolvesPointerToNearestVisibleCodePointBoundary() {
      java.util.function.ToDoubleFunction<String> measure = s -> s.codePointCount(0, s.length()) * 10;
      String text = "ab😀cd";
      var window = ClickGuiSearchText.window(text, 6, 30, measure);
      assertEquals(2, ClickGuiSearchText.caretAt(window, text, -10, measure));
      assertEquals(2, ClickGuiSearchText.caretAt(window, text, 4, measure));
      assertEquals(4, ClickGuiSearchText.caretAt(window, text, 6, measure));
      assertEquals(5, ClickGuiSearchText.caretAt(window, text, 16, measure));
      assertEquals(6, ClickGuiSearchText.caretAt(window, text, 100, measure));
   }
}
