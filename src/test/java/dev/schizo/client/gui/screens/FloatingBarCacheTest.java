package dev.schizo.client.gui.screens;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FloatingBarCacheTest {
   @Test void viewportChangesInvalidateGeometryButStableDimensionsReuseIt() {
      var cache = new FloatingBarCache();
      var first = cache.geometry(800, 600);
      assertSame(first, cache.geometry(800, 600));
      assertEquals(FloatingGuiBar.fit(800, 600), first);
      var resized = cache.geometry(800, 480);
      assertNotSame(first, resized);
      assertEquals(FloatingGuiBar.fit(800, 480), resized);
      assertNotSame(resized, cache.geometry(640, 480));
   }

   @Test void stableFontAndWidthAvoidRepeatedMeasurements() {
      var cache = new FloatingBarCache();
      var calls = new AtomicInteger();
      ToDoubleFunction<String> measure = text -> { calls.incrementAndGet(); return text.length() * 5; };
      var font = new Object();
      String[] full = {"HUD", "Performance"};
      String[] shortNames = {"HUD", "Perf"};
      var first = cache.labels(30, font, full, shortNames, measure);
      assertEquals(new FloatingBarCache.Label("HUD", 15), first[0]);
      assertEquals(new FloatingBarCache.Label("Perf", 20), first[1]);
      int count = calls.get();
      assertSame(first, cache.labels(30, font, full, shortNames, measure));
      assertEquals(count, calls.get());
      assertEquals("Performance", cache.labels(80, font, full, shortNames, measure)[1].text());
      assertTrue(calls.get() > count);
      assertNotSame(first, cache.labels(30, new Object(), full, shortNames, measure));
   }

   @Test void unstableMetricsNeverReuseMeasuredLabels() {
      var cache = new FloatingBarCache();
      String[] full = {"Health"}, abbreviated = {"HP"};
      Object font = new Object();
      assertEquals("Health", cache.labels(40, font, full, abbreviated, String::length)[0].text());
      assertEquals("HP", cache.labels(40, null, full, abbreviated, text -> text.length() * 10)[0].text());
      assertEquals("Health", cache.labels(40, null, full, abbreviated, String::length)[0].text());
      assertEquals("HP", cache.labels(40, font, full, abbreviated, text -> text.length() * 10)[0].text());
   }

   @Test void smallestFallbackKeepsCompleteUnicodeCodePoint() {
      var cache = new FloatingBarCache();
      var labels = cache.labels(2, null, new String[]{"Long"}, new String[]{"😀A"}, String::length);
      assertEquals("😀", labels[0].text());
      assertEquals(2F, labels[0].width());
   }
}
