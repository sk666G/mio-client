package dev.schizo.client.render;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AtlasTextWidthCacheTest {
   @Test void preservesLegacyFormattingAndUnicodeWidths() {
      var calls = new AtomicInteger();
      var cache = new AtlasTextWidthCache(8, cp -> {
         calls.incrementAndGet();
         return cp == 0x1F600 ? 12 : 8;
      });
      assertEquals(0, cache.width(null));
      assertEquals(1, cache.width(""));
      assertEquals(1, cache.width("§a§"));
      assertEquals(8, cache.width("a§cb😀"));
      assertEquals(3, calls.get());
      assertEquals(8, cache.width(new String("a§cb😀")));
      assertEquals(3, calls.get());
      assertEquals(3, cache.width("§😀a"));
   }

   @Test void boundedCacheEvictsLeastRecentlyUsedAndBypassesLongStrings() {
      var calls = new AtomicInteger();
      var cache = new AtlasTextWidthCache(2, cp -> {
         calls.incrementAndGet();
         return 4;
      });
      cache.width("a");
      cache.width("b");
      cache.width("a");
      cache.width("c");
      cache.width("a");
      assertEquals(3, calls.get());
      cache.width("b");
      assertEquals(4, calls.get());
      String longText = "a".repeat(257);
      assertEquals(258, cache.width(longText));
      assertEquals(258, cache.width(longText));
      assertEquals(518, calls.get());
   }

   @Test void atlasGeometryChangeInvalidatesOldMeasurements() {
      var glyphWidth = new AtomicInteger(8);
      var cache = new AtlasTextWidthCache(4, cp -> glyphWidth.get());
      assertEquals(5, cache.width("ab"));
      glyphWidth.set(16);
      cache.clear();
      assertEquals(9, cache.width("ab"));
   }
}
