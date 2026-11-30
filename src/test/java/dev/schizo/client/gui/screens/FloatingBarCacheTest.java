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
      var labels = cache.labels(4, null, new String[]{"Long"}, new String[]{"😀A"}, String::length);
      assertEquals("😀", labels[0].text());
      assertEquals(2F, labels[0].width());
   }

   @Test void finalGlyphCannotOverflowEvenAtExtremeFontWidths() {
      var cache = new FloatingBarCache();
      var labels = cache.labels(10, null, new String[]{"Performance"}, new String[]{"P"}, text -> text.length() * 20);
      assertEquals(new FloatingBarCache.Label("", 0), labels[0]);
      assertEquals(new FloatingBarCache.Label("", 0),
         cache.labels(10, null, new String[]{"HUD"}, new String[]{"H"}, text -> Double.NaN)[0]);
   }

   @Test void searchHintSelectsOnlyCompleteFittingText() {
      assertEquals("Search [Ctrl+F]  |  Navigate [Tab]", FloatingBarCache.searchHint(40, String::length));
      assertEquals("Search  [Ctrl+F]", FloatingBarCache.searchHint(16, String::length));
      assertEquals("Search", FloatingBarCache.searchHint(6, String::length));
      assertEquals("", FloatingBarCache.searchHint(5, String::length));
      assertEquals("", FloatingBarCache.searchHint(Float.NaN, String::length));
   }

   @Test void labelsNeverExceedButtonWidthAcrossViewportAndFontMatrix() {
      var cache = new FloatingBarCache();
      String[] full = {"HUD", "Performance", "Profiles", "Health", "Themes", "Quick access"};
      String[] abbreviated = {"HUD", "Perf", "Prof", "Health", "Theme", "Quick"};
      for (int viewport : new int[]{80, 120, 240, 320, 480, 854, 1920, 3840}) {
         var bar = cache.geometry(viewport, 250);
         for (int glyphWidth : new int[]{3, 5, 8, 12, 24, 48}) {
            var labels = cache.labels(bar.toolWidth(), null, full, abbreviated,
               value -> value.codePointCount(0, value.length()) * glyphWidth);
            for (var label : labels) {
               assertTrue(label.width() <= Math.max(0, bar.toolWidth() - 2));
            }
         }
      }
   }
   @Test void onDemandSearchIsCompactCenteredAndCached() {
      var cache = new FloatingBarCache();
      for (int width : new int[]{80, 120, 320, 854, 1920}) {
         var field = cache.searchGeometry(width, 250);
         assertSame(field, cache.searchGeometry(width, 250));
         assertTrue(field.width() <= 300);
         assertEquals((width - field.width()) / 2, field.x());
         assertTrue(field.searchHit(field.x() + field.width() / 2.0, 230));
         assertFalse(field.searchHit(field.right(), 230));
         assertFalse(field.searchHit(field.x(), 242));
      }
   }
}
