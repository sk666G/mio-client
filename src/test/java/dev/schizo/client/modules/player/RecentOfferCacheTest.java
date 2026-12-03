package dev.schizo.client.modules.player;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecentOfferCacheTest {
   private static UUID id(long number) { return new UUID(0, number); }

   @Test
   void oldestSnapshotsEvictedWhenCapacityIsReached() {
      var cache = new RecentOfferCache<Integer>(512, 1_000_000);
      Object world = new Object();
      for (int i = 0; i < 10_000; i++) {
         cache.put(world, id(i), List.of(i), i);
         assertTrue(cache.size() <= 512);
      }
      assertNull(cache.get(world, id(9487), 10_000));
      assertEquals(List.of(9488), cache.get(world, id(9488), 10_000));
      assertEquals(512, cache.size());
   }

   @Test
   void expiryAndRefreshFollowMonotonicAgeIncludingClockWrap() {
      var cache = new RecentOfferCache<String>(4, 30);
      Object world = new Object();
      long start = Long.MAX_VALUE - 20;
      cache.put(world, id(1), List.of("old"), start);
      cache.put(world, id(2), List.of("second"), start + 10);
      cache.put(world, id(1), List.of("refreshed"), start + 20);
      cache.maintain(world, start + 41);
      assertNull(cache.get(world, id(2), start + 41));
      assertEquals(List.of("refreshed"), cache.get(world, id(1), start + 41));
      cache.maintain(world, start + 51);
      assertEquals(0, cache.size());
   }

   @Test
   void worldReplacementAndDisconnectClearEvenWithoutReads() {
      var cache = new RecentOfferCache<Integer>(16, 1000);
      Object world = new String("world");
      for (int i = 0; i < 1000; i++) {
         cache.put(world, id(1), List.of(i), 0);
         Object next = new String("world");
         assertEquals(world, next);
         cache.maintain(next, 1);
         assertEquals(0, cache.size());
         assertNull(cache.get(next, id(1), 1));
         world = next;
      }
      cache.put(world, id(1), List.of(1), 0);
      cache.maintain(null, 1);
      assertEquals(0, cache.size());
      cache.clear();
      assertNull(cache.get(null, id(1), 2));
   }

   @Test
   void snapshotsAreImmutableAndUuidIdentitySeparatesVillagers() {
      var cache = new RecentOfferCache<Integer>(4, 1000);
      Object world = new Object();
      var list = new ArrayList<>(List.of(1));
      cache.put(world, id(1), list, 0);
      list.add(2);
      assertEquals(List.of(1), cache.get(world, id(1), 1));
      assertThrows(UnsupportedOperationException.class, () -> cache.get(world, id(1), 1).add(3));
      assertNull(cache.get(world, id(2), 1));
   }
}
