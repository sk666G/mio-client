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

   @Test void invalidWidthsDoNotMeasure() {
      var cache = new FittedLabelCache(2);
      assertEquals("", cache.fit("label", Float.NaN, new Object(), s -> { throw new AssertionError(); }));
      assertEquals("", cache.fit("label", 0, null, s -> { throw new AssertionError(); }));
      assertThrows(IllegalArgumentException.class, () -> new FittedLabelCache(0));
   }
}
