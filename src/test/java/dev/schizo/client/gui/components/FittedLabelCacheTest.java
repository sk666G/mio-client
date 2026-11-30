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

   @Test void invalidWidthsDoNotMeasure() {
      var cache = new FittedLabelCache(2);
      assertEquals("", cache.fit("label", Float.NaN, new Object(), s -> { throw new AssertionError(); }));
      assertEquals("", cache.fit("label", 0, null, s -> { throw new AssertionError(); }));
      assertThrows(IllegalArgumentException.class, () -> new FittedLabelCache(0));
   }
}
