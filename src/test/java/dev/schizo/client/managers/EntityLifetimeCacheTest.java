package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EntityLifetimeCacheTest {
   private record Entity(int id) {}
   private record Prediction(Entity owner) {}

   private static void refresh(EntityLifetimeCache<Entity, Prediction> cache, List<Entity> live) {
      cache.refresh(live, Entity::id, Prediction::new, ignored -> {});
   }

   @Test
   void reusedIdCannotReturnOrRetainOldPrediction() {
      var cache = new EntityLifetimeCache<Entity, Prediction>();
      cache.synchronize(new Object(), new Object());
      Entity old = new Entity(7);
      Entity replacement = new Entity(7);
      assertEquals(old, replacement);
      refresh(cache, List.of(old));
      Prediction original = cache.get(7, old);
      assertNotNull(original);
      assertNull(cache.get(7, replacement));
      refresh(cache, List.of(replacement));
      assertNull(cache.get(7, old));
      assertSame(replacement, cache.get(7, replacement).owner());
      assertNotSame(original, cache.get(7, replacement));
      assertEquals(1, cache.size());
   }

   @Test
   void missedRemovalAndEmptyRosterReleaseEntries() {
      var cache = new EntityLifetimeCache<Entity, Prediction>();
      cache.synchronize(new Object(), new Object());
      Entity a = new Entity(1), b = new Entity(2);
      refresh(cache, List.of(a, b));
      Prediction kept = cache.get(1, a);
      refresh(cache, List.of(a));
      assertSame(kept, cache.get(1, a));
      assertNull(cache.get(2, b));
      assertEquals(1, cache.size());
      refresh(cache, List.of());
      assertEquals(0, cache.size());
   }

   @Test
   void repeatedWorldAndPlayerReplacementsLeaveNoPreviousEntries() {
      var cache = new EntityLifetimeCache<Entity, Prediction>();
      Object level = new Object(), player = new Object();
      assertTrue(cache.synchronize(level, player));
      for (int cycle = 0; cycle < 1000; cycle++) {
         var entities = new ArrayList<Entity>();
         for (int id = 0; id < 64; id++) entities.add(new Entity(id));
         refresh(cache, entities);
         assertEquals(64, cache.size());
         assertFalse(cache.synchronize(level, player));
         if (cycle % 2 == 0) level = new Object();
         else player = new Object();
         assertTrue(cache.synchronize(level, player));
         assertEquals(0, cache.size());
         for (Entity entity : entities) assertNull(cache.get(entity.id(), entity));
      }
      assertTrue(cache.synchronize(null, player));
      assertFalse(cache.owns(level, player));
      refresh(cache, List.of(new Entity(1)));
      assertEquals(0, cache.size());
      cache.clear();
      assertFalse(cache.synchronize(null, null));
   }

   @Test
   void disconnectedAndRepeatedCleanupCannotRepopulateCache() {
      var cache = new EntityLifetimeCache<Entity, Prediction>();
      Object level = new Object(), player = new Object();
      cache.synchronize(level, player);
      Entity e = new Entity(1);
      refresh(cache, List.of(e));
      cache.remove(1);
      assertNull(cache.get(1, e));
      cache.clear();
      cache.clear();
      refresh(cache, List.of(e));
      assertEquals(0, cache.size());
      assertFalse(cache.owns(level, player));
      assertTrue(cache.synchronize(level, player));
      refresh(cache, List.of(e));
      assertEquals(1, cache.size());
   }
}
