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
   void emptyPrefixUsesTheSameOriginAsMouseHitTesting() {
      java.util.function.ToDoubleFunction<String> padded = s -> s.length() * 10 + 1;
      assertEquals(0F, ClickGuiSearchText.prefixWidth("abc", 1, 1, padded));
      assertEquals(11F, ClickGuiSearchText.prefixWidth("abc", 1, 2, padded));
      var window = new ClickGuiSearchText.Window(1, 3, "bc");
      assertEquals(1, ClickGuiSearchText.caretAt(window, "abc", 5.4D, padded));
      assertEquals(2, ClickGuiSearchText.caretAt(window, "abc", 5.6D, padded));
      assertEquals(0F, ClickGuiSearchText.prefixWidth("abc", 0, 1, s -> Double.NaN));
   }

   @Test
   void invalidFontMeasurementsCannotOverflowTheSearchViewport() {
      String text = "ab😀cd";
      for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1D}) {
         var window = ClickGuiSearchText.window(text, text.length(), 20F, ignored -> invalid);
         assertEquals(new ClickGuiSearchText.Window(text.length(), text.length(), ""), window);
      }
      assertEquals(new ClickGuiSearchText.Window(2, 6, "😀cd"),
         ClickGuiSearchText.window(text, 6, 30F, s -> s.codePointCount(0, s.length()) * 10D));
      assertEquals(new ClickGuiSearchText.Window(2, 2, ""),
         ClickGuiSearchText.window(text, 3, Float.NaN, String::length));
   }

   @Test
   void pointerMappingFailsClosedWhenFontMeasurementsBecomeInvalid() {
      String text = "abc";
      var window = new ClickGuiSearchText.Window(1, 3, "bc");
      assertEquals(1, ClickGuiSearchText.caretAt(window, text, 10D, ignored -> Double.NaN));
      assertEquals(1, ClickGuiSearchText.caretAt(window, text, Double.NaN, String::length));
   }

   @Test
   void failedWindowMeasurementsRetryWithoutChangingFontOrQuery() {
      var cache = new ClickGuiSearchText.WindowCache();
      Object font = new Object();
      assertEquals("", cache.resolve("abc", 3, 30F, font, s -> Double.NaN).text());
      var valid = cache.resolve("abc", 3, 30F, font, s -> s.length() * 10D);
      assertEquals("abc", valid.text());
      assertSame(valid, cache.resolve("abc", 3, 30F, font, s -> {
         throw new AssertionError("Valid window was not cached");
      }));
   }

   @Test
   void fallbackWindowFromOneInvalidSampleIsNotCached() {
      var cache = new ClickGuiSearchText.WindowCache();
      Object font = new Object();
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      var fallback = cache.resolve("abc", 3, 30F, font,
         s -> calls.getAndIncrement() == 0 ? -1D : s.length() * 10D);
      assertEquals("bc", fallback.text());
      assertEquals("abc", cache.resolve("abc", 3, 30F, font, s -> s.length() * 10D).text());
   }

   @Test
   void validEmptyWindowCanBeCachedButDynamicFontsAndResetInvalidateIt() {
      var cache = new ClickGuiSearchText.WindowCache();
      Object font = new Object();
      var empty = cache.resolve("abc", 3, 1F, font, s -> s.length() * 10D);
      assertEquals("", empty.text());
      assertSame(empty, cache.resolve("abc", 3, 1F, font, s -> {
         throw new AssertionError("Valid narrow window should be cached");
      }));
      assertEquals("c", cache.resolve("abc", 3, 1F, null, String::length).text());
      assertEquals("abc", cache.resolve("abc", 3, 1F, font, s -> 0D).text());
      cache.clear();
      assertEquals("", cache.resolve("abc", 3, 1F, font, s -> s.length() * 10D).text());
   }

   @Test
   void completionPreviewRequiresVisibleEndAndNoSelection() {
      var full = new ClickGuiSearchText.Window(0, 3, "abc");
      var clipped = new ClickGuiSearchText.Window(0, 2, "ab");
      var atEnd = ClickGuiSearchText.selection(3, 3, 3);
      assertTrue(ClickGuiSearchText.canPreviewCompletion(3, full, atEnd));
      assertFalse(ClickGuiSearchText.canPreviewCompletion(3, full, ClickGuiSearchText.selection(3, 3, 1)));
      assertFalse(ClickGuiSearchText.canPreviewCompletion(3, full, ClickGuiSearchText.selection(3, 1, 3)));
      assertFalse(ClickGuiSearchText.canPreviewCompletion(3, full, ClickGuiSearchText.selection(3, 1, 1)));
      assertFalse(ClickGuiSearchText.canPreviewCompletion(3, clipped, atEnd));
      assertTrue(ClickGuiSearchText.canPreviewCompletion(3, new ClickGuiSearchText.Window(2, 3, "c"), atEnd));
   }

   @Test
   void selectionHitTestingCanRejectMalformedMeasurementsWithoutMovingCaret() {
      String text = "a😀b";
      var window = new ClickGuiSearchText.Window(0, text.length(), text);
      for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, -1D, Double.MAX_VALUE}) {
         assertEquals(-1, ClickGuiSearchText.caretAt(window, text, 12D, ignored -> invalid, -1));
      }
      assertEquals(-1, ClickGuiSearchText.caretAt(window, text, Double.POSITIVE_INFINITY, String::length, -1));
      assertEquals(-1, ClickGuiSearchText.caretAt(window, text, 12D,
         s -> s.length() == 1 ? 10D : 5D, -1));
      assertEquals(3, ClickGuiSearchText.caretAt(window, text, 16D,
         s -> s.codePointCount(0, s.length()) * 10D, -1));
   }

   @Test
   void tabCompletionRequiresAnUnselectedCaretAtTheQueryEnd() {
      assertTrue(ClickGuiSearchText.canAcceptCompletion(5, ClickGuiSearchText.selection(5, 5, 5)));
      assertFalse(ClickGuiSearchText.canAcceptCompletion(5, ClickGuiSearchText.selection(5, 5, 2)));
      assertFalse(ClickGuiSearchText.canAcceptCompletion(5, ClickGuiSearchText.selection(5, 2, 5)));
      assertFalse(ClickGuiSearchText.canAcceptCompletion(5, ClickGuiSearchText.selection(5, 2, 2)));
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
   @Test void exactMatchSupersedesAnEarlierPrefixSuggestion() {
      String first = ClickGuiSearchText.completionSuffix("ExamplePanel", "Example");
      String exact = ClickGuiSearchText.completionSuffix("Example", "Example");
      assertEquals("Panel", ClickGuiSearchText.preferredSuffix(null, first));
      assertEquals("Panel", ClickGuiSearchText.preferredSuffix(first, "Other"));
      assertEquals("", ClickGuiSearchText.preferredSuffix(first, exact));
      assertEquals("", ClickGuiSearchText.preferredSuffix(exact, first));
   }

   @Test void enterDoesNotApplyInvisibleCompletionDuringAnEdit() {
      assertEquals("Crosshair", ClickGuiSearchText.submittedQuery("Crosshai", "r",
         ClickGuiSearchText.selection(8, 8, 8)));
      assertEquals("Crosshai", ClickGuiSearchText.submittedQuery("Crosshai", "r",
         ClickGuiSearchText.selection(8, 2, 8)));
      assertEquals("Crosshai", ClickGuiSearchText.submittedQuery("Crosshai", "r",
         ClickGuiSearchText.selection(8, 8, 2)));
      assertEquals("Crosshai", ClickGuiSearchText.submittedQuery("Crosshai", "r",
         ClickGuiSearchText.selection(8, 2, 2)));
      assertEquals("Crosshair", ClickGuiSearchText.submittedQuery("Crosshair", "",
         ClickGuiSearchText.selection(9, 2, 2)));
   }
}
