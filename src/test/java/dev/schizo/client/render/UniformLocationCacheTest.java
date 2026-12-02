package dev.schizo.client.render;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UniformLocationCacheTest {
   @Test void activeAndInactiveLocationsAreEachResolvedOnlyOnce() {
      var calls = new AtomicInteger();
      var cache = new UniformLocationCache(name -> {
         calls.incrementAndGet();
         return "active".equals(name) ? 0 : -1;
      });
      for (int i = 0; i < 1000; i++) {
         assertEquals(0, cache.get(new String("active")));
         assertEquals(-1, cache.get(new String("inactive")));
      }
      assertEquals(2, calls.get());
   }

   @Test void programCachesDoNotShareLocations() {
      var first = new UniformLocationCache(name -> 4);
      var second = new UniformLocationCache(name -> -1);
      assertEquals(4, first.get("u_Time"));
      assertEquals(-1, second.get("u_Time"));
   }

   @Test void failedResolutionIsNotCached() {
      var calls = new AtomicInteger();
      var cache = new UniformLocationCache(name -> {
         if (calls.incrementAndGet() == 1) throw new IllegalStateException("test");
         return 2;
      });
      assertThrows(IllegalStateException.class, () -> cache.get("u_Size"));
      assertEquals(2, cache.get("u_Size"));
      assertEquals(2, cache.get("u_Size"));
      assertEquals(2, calls.get());
   }

   @Test void impossibleNegativeLocationDoesNotBecomeAValidCacheEntry() {
      var calls = new AtomicInteger();
      var cache = new UniformLocationCache(name -> calls.incrementAndGet() == 1 ? -2 : 1);
      assertThrows(IllegalStateException.class, () -> cache.get("u_Size"));
      assertEquals(1, cache.get("u_Size"));
   }
}
