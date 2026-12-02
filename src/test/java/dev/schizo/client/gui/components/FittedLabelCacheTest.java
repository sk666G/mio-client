package dev.schizo.client.gui.components;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FittedLabelCacheTest {
   @Test void repeatedLabelsReuseMeasurementsUntilFontIdentityChanges() {
      var cache = new FittedLabelCache(4);
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      Object font = new Object();
      assertEquals("abcd...", cache.fit("abcdefghij", 7, font, measure));
      int first = calls.get();
      assertEquals("abcd...", cache.fit(new String("abcdefghij"), 7, font, measure));
      assertEquals(first, calls.get());
      assertEquals("abc...", cache.fit("abcdefghij", 6, font, measure));
      assertTrue(calls.get() > first);
      assertEquals("...", cache.fit("abcdefghij", 7, new Object(), s -> s.length() * 2));
   }

   @Test void dynamicMetricsBypassAndInvalidateCache() {
      var cache = new FittedLabelCache(4);
      Object font = new Object();
      assertEquals("abc", cache.fit("abc", 3, font, String::length));
      assertEquals("", cache.fit("abc", 3, null, s -> s.length() * 2));
      assertEquals("abc", cache.fit("abc", 3, null, String::length));
      assertEquals("", cache.fit("abc", 3, font, s -> s.length() * 2));
   }

   @Test void accessOrderEvictionAndOversizedInputRemainBounded() {
      var cache = new FittedLabelCache(2);
      Object font = new Object();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      cache.fit("a", 5, font, measure);
      cache.fit("b", 5, font, measure);
      cache.fit("a", 5, font, measure);
      cache.fit("c", 5, font, measure);
      int before = calls.get();
      cache.fit("a", 5, font, measure);
      assertEquals(before, calls.get());
      // Evict the independently bounded raw widths before checking a fitting miss.
      cache.width("d", font, measure);
      cache.width("e", font, measure);
      before = calls.get();
      cache.fit("b", 5, font, measure);
      assertTrue(calls.get() > before);
      String large = "x".repeat(257);
      cache.fit(large, 5, font, measure);
      before = calls.get();
      cache.fit(large, 5, font, measure);
      assertTrue(calls.get() > before);
   }

   @Test void repeatedWidthMeasurementsReuseStableFontAndInvalidateBothCaches() {
      var cache = new FittedLabelCache(2);
      Object font = new Object();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      assertEquals(3F, cache.width("abc", font, measure));
      assertEquals(3F, cache.width(new String("abc"), font, measure));
      assertEquals(1, calls.get());
      cache.fit("abc", 3F, new Object(), String::length);
      assertEquals(6F, cache.width("abc", font, s -> s.length() * 2));
      assertEquals(9F, cache.width("abc", null, s -> s.length() * 3));
      assertEquals(3F, cache.width("abc", font, measure));
      assertEquals(2, calls.get());
   }

   @Test void measuredWidthCacheIsBoundedAndNeverRetainsInvalidOrDynamicMeasurements() {
      var cache = new FittedLabelCache(2);
      Object font = new Object();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      cache.width("a", font, measure);
      cache.width("b", font, measure);
      cache.width("a", font, measure);
      cache.width("c", font, measure);
      assertEquals(3, calls.get());
      cache.width("a", font, measure);
      assertEquals(3, calls.get());
      cache.width("b", font, measure);
      assertEquals(4, calls.get());
      String oversized = "x".repeat(257);
      cache.width(oversized, font, measure);
      cache.width(oversized, font, measure);
      assertEquals(6, calls.get());
      assertEquals(0F, cache.width("invalid", font, s -> Double.NaN));
      assertEquals(7F, cache.width("invalid", font, measure));
      cache.width("a", null, measure);
      cache.width("a", null, measure);
      assertEquals(9, calls.get());
   }

   @Test void fittingAndAlignmentShareStableMeasurementsInBothDirections() {
      var cache = new FittedLabelCache(16);
      Object font = new Object();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      assertEquals("abc", cache.fit("abc", 5, font, measure));
      assertEquals(3F, cache.width("abc", font, measure));
      assertEquals(1, calls.get());
      assertEquals(3F, cache.width("def", font, measure));
      assertEquals("def", cache.fit("def", 5, font, measure));
      assertEquals("def", cache.fit("def", 4, font, measure));
      assertEquals(2, calls.get());
      String fitted = cache.fit("abcdefgh", 6, font, measure);
      assertEquals("abc...", fitted);
      int before = calls.get();
      assertEquals(6F, cache.width(fitted, font, measure));
      assertEquals(before, calls.get());
   }

   @Test void sharedMeasurementsPreserveDoublePrecisionAndRejectInvalidWidths() {
      var cache = new FittedLabelCache(16);
      Object font = new Object();
      ToDoubleFunction<String> precise = s -> s.equals("abc") ? 3.00000001D : s.length();
      assertEquals(3F, cache.width("abc", font, precise));
      assertEquals("...", cache.fit("abc", 3F, font, precise));
      assertEquals(0F, cache.width("invalid", font, s -> Double.NaN));
      assertEquals("...", cache.fit("invalid", 3F, font,
         s -> s.equals("invalid") ? Double.NaN : s.length()));
   }

   @Test void transientInvalidMeasurementsDoNotFreezeFittedLabels() {
      var cache = new FittedLabelCache(16);
      Object font = new Object();
      var invalid = new java.util.concurrent.atomic.AtomicBoolean(true);
      ToDoubleFunction<String> measure = s -> invalid.get() && s.equals("label") ? Double.NaN : s.length();
      assertEquals("la...", cache.fit("label", 5F, font, measure));
      invalid.set(false);
      assertEquals("label", cache.fit("label", 5F, font, measure));
      assertEquals("label", cache.fit("label", 5F, font, s -> { throw new AssertionError(); }));
   }

   @Test void invalidEllipsisMeasurementDoesNotFreezeEmptyLabel() {
      var cache = new FittedLabelCache(16);
      Object font = new Object();
      var invalid = new java.util.concurrent.atomic.AtomicBoolean(true);
      ToDoubleFunction<String> measure = s -> invalid.get() && s.equals("...") ? -1D : s.length();
      assertEquals("", cache.fit("abcdefgh", 5F, font, measure));
      invalid.set(false);
      assertEquals("ab...", cache.fit("abcdefgh", 5F, font, measure));
   }

   @Test void rawWidthDistinguishesFailedMeasurementsFromZeroAndSharesCache() {
      var cache = new FittedLabelCache(16);
      Object font = new Object();
      for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, -1D, Double.MAX_VALUE}) {
         assertTrue(Float.isNaN(cache.widthOrNaN("label", font, s -> invalid)));
      }
      assertEquals(5F, cache.widthOrNaN("label", font, String::length));
      assertEquals(5F, cache.width("label", font, s -> { throw new AssertionError(); }));
      assertEquals("label", cache.fit("label", 5F, font, s -> { throw new AssertionError(); }));
      assertEquals(0F, cache.widthOrNaN("empty", font, s -> 0D));
      assertEquals(0F, cache.widthOrNaN("empty", font, s -> { throw new AssertionError(); }));
      assertTrue(Float.isNaN(cache.widthOrNaN("label", null, s -> Double.NaN)));
      assertEquals(10F, cache.widthOrNaN("label", font, s -> s.length() * 2D));
   }

   @Test void fullLabelsReuseExactWidthsAcrossResizesWithoutOccupyingTruncationCache() {
      var cache = new FittedLabelCache(2);
      Object font = new Object();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = s -> { calls.incrementAndGet(); return s.length(); };
      String truncated = cache.fit("abcdefgh", 4F, font, measure);
      assertEquals("a...", truncated);
      assertEquals("ok", cache.fit("ok", 4F, font, measure));
      int before = calls.get();
      for (int width = 2; width <= 100; width++) {
         assertEquals("ok", cache.fit("ok", width, font, measure));
      }
      assertEquals(before, calls.get());
      assertEquals("yes", cache.fit("yes", 10F, font, measure));
      assertSame(truncated, cache.fit("abcdefgh", 4F, font, measure));
      assertEquals("abcdefgh", cache.fit("abcdefgh", 20F, font, measure));
      assertEquals("...", cache.fit("abcdefgh", 3F, font, measure));
   }

   @Test void fullLabelFastPathUsesExactPrecisionAndNeverSurvivesIdentityChanges() {
      var cache = new FittedLabelCache(8);
      Object font = new Object();
      assertEquals(3F, cache.width("abc", font, s -> 3.00000001D));
      assertEquals("...", cache.fit("abc", 3F, font, s -> s.length()));
      assertEquals("abc", cache.fit("abc", 4F, font, s -> { throw new AssertionError(); }));
      assertEquals("", cache.fit("abc", 3F, new Object(), s -> s.length() * 2));
   }

   @Test void invalidWidthsDoNotMeasure() {
      var cache = new FittedLabelCache(2);
      assertEquals("", cache.fit("label", Float.NaN, new Object(), s -> { throw new AssertionError(); }));
      assertEquals("", cache.fit("label", 0, null, s -> { throw new AssertionError(); }));
      assertThrows(IllegalArgumentException.class, () -> new FittedLabelCache(0));
   }
}
