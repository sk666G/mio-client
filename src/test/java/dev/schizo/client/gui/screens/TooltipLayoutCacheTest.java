package dev.schizo.client.gui.screens;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TooltipLayoutCacheTest {
   @Test void invalidMeasurementsRecoverWithoutWaitingForCacheExpiry() {
      var cache = new TooltipLayoutCache();
      Object font = new Object();
      var invalid = new AtomicBoolean(true);
      java.util.function.ToDoubleFunction<String> measure =
         text -> invalid.get() && !text.equals("…") ? Double.NaN : text.length();
      assertEquals(List.of("…"), cache.resolve("hello", 20, 2, font, 0L, measure).lines());
      invalid.set(false);
      assertEquals(List.of("hello"), cache.resolve("hello", 20, 2, font, 1L, measure).lines());
   }

   @Test void emptyLayoutIsRetryableAndValidLayoutIsReused() {
      var cache = new TooltipLayoutCache();
      Object font = new Object();
      assertTrue(cache.resolve("hello", 20, 2, font, 0L, s -> -1D).lines().isEmpty());
      var valid = cache.resolve("hello", 20, 2, font, 1L, String::length);
      assertSame(valid, cache.resolve("hello", 20, 2, font, 2L,
         s -> { throw new AssertionError("Cache miss"); }));
      assertNotSame(valid, cache.resolve("hello", 20, 2, font, 500_000_001L, String::length));
   }

   @Test void geometryIdentityAndClockChangesInvalidateLayout() {
      var cache = new TooltipLayoutCache();
      Object font = new Object();
      var initial = cache.resolve("hello", 20, 2, font, 10L, String::length);
      var narrow = cache.resolve("hello", 3, 2, font, 11L, String::length);
      assertNotSame(initial, narrow);
      var changedFont = cache.resolve("hello", 3, 2, new Object(), 12L, String::length);
      assertNotSame(narrow, changedFont);
      var before = cache.resolve("hello", 20, 2, font, 20L, String::length);
      assertNotSame(before, cache.resolve("hello", 20, 2, font, 19L, String::length));
   }

   @Test void dynamicFontsBypassAndInvalidateStoredLayout() {
      var cache = new TooltipLayoutCache();
      Object font = new Object();
      var initial = cache.resolve("hello", 20, 2, font, 0L, String::length);
      assertEquals(10F, cache.resolve("hello", 20, 2, null, 1L, s -> s.length() * 2).width());
      assertEquals(15F, cache.resolve("hello", 20, 2, null, 2L, s -> s.length() * 3).width());
      assertNotSame(initial, cache.resolve("hello", 20, 2, font, 3L, String::length));
      cache.clear();
      assertEquals(10F, cache.resolve("hello", 20, 2, font, 4L, s -> s.length() * 2).width());
   }
}
