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

   @Test void prefixMeasurementsShareEqualEndpointsAndStableSamples() {
      var widths = new TextEditorGeometry.PrefixWidths();
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      java.util.function.ToDoubleFunction<String> measure = s -> {
         calls.incrementAndGet();
         return MEASURE.applyAsDouble(s);
      };
      Object atlas = new Object();
      widths.begin("a😀b", atlas);
      assertEquals(30F, widths.width(4, measure));
      assertEquals(20F, widths.width(3, measure));
      assertEquals(20F, widths.width(3, measure));
      assertEquals(30F, widths.width(4, measure));
      assertEquals(2, calls.get());
      widths.begin(new String("a😀b"), atlas);
      assertEquals(20F, widths.width(3, measure));
      assertEquals(2, calls.get());
      widths.begin("a😀b", new Object());
      assertEquals(20F, widths.width(3, measure));
      assertEquals(3, calls.get());
      widths.begin("xy", atlas);
      assertEquals(20F, widths.width(2, measure));
      assertEquals(4, calls.get());
   }

   @Test void unstableFontsAndInvalidWidthsNeverPersistAcrossSamples() {
      var widths = new TextEditorGeometry.PrefixWidths();
      widths.begin("abc", null);
      assertEquals(3F, widths.width(3, String::length));
      assertEquals(3F, widths.width(3, s -> { throw new AssertionError(); }));
      widths.begin("abc", null);
      assertEquals(6F, widths.width(3, s -> s.length() * 2));
      Object atlas = new Object();
      widths.begin("abc", atlas);
      assertEquals(0F, widths.width(3, s -> Double.NaN));
      assertEquals(0F, widths.width(3, s -> -1D));
      assertEquals(3F, widths.width(3, String::length));
      widths.clear();
      widths.begin("abc", atlas);
      assertEquals(9F, widths.width(3, s -> s.length() * 3));
   }

   @Test void prefixCacheRemainsBounded() {
      var widths = new TextEditorGeometry.PrefixWidths();
      widths.begin("abcdef", new Object());
      for (int i = 0; i < 5; i++) assertEquals((float)i, widths.width(i, String::length));
      assertEquals(4F, widths.width(4, s -> { throw new AssertionError(); }));
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      assertEquals(0F, widths.width(0, s -> { calls.incrementAndGet(); return 0; }));
      assertEquals(1, calls.get());
   }

   @Test void releaseSamplesOnlyNewValidPointerPositions() {
      assertFalse(TextEditorGeometry.shouldSampleRelease(120, 10, 120));
      assertTrue(TextEditorGeometry.shouldSampleRelease(121, 10, 120));
      assertFalse(TextEditorGeometry.shouldSampleRelease(-1, -1, 120));
      assertFalse(TextEditorGeometry.shouldSampleRelease(Double.NaN, 10, 120));
      assertFalse(TextEditorGeometry.shouldSampleRelease(121, Double.POSITIVE_INFINITY, 120));
      assertTrue(TextEditorGeometry.validPointer(-1, 10));
   }

   @Test void invalidGeometryCannotPoisonScrollOffset() {
      assertEquals(60F, TextEditorGeometry.scroll(Float.NaN, 100, 100, 40));
      assertEquals(20F, TextEditorGeometry.scroll(20, Float.NaN, 100, 40));
      assertEquals(0F, TextEditorGeometry.scroll(20, 100, Float.NaN, 40));
      assertEquals(0F, TextEditorGeometry.scroll(20, 100, 100, Float.POSITIVE_INFINITY));
      assertEquals(60F, TextEditorGeometry.scroll(0, 1000, 100, 40));
      assertEquals(0F, TextEditorGeometry.scroll(60, -10, 100, 40));
   }

   @Test void scrollingKeepsCaretInViewportAndClampsAfterDeletion() {
      assertEquals(60F, TextEditorGeometry.scroll(0, 100, 100, 40));
      assertEquals(60F, TextEditorGeometry.scroll(60, 75, 100, 40));
      assertEquals(10F, TextEditorGeometry.scroll(60, 10, 100, 40));
      assertEquals(0F, TextEditorGeometry.scroll(60, 10, 20, 40));
      assertEquals(0F, TextEditorGeometry.scroll(60, 10, 100, 0));
   }
}
