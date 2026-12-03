package dev.schizo.client.utils.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class WorldScopedResourceTest {
   @Test
   void repeatedWorldReplacementsNeverReusePreviousRegistryResource() {
      var cache = new WorldScopedResource<Object>();
      AtomicInteger created = new AtomicInteger();
      Object previous = null;
      for (int i = 0; i < 1000; i++) {
         Object level = new Object();
         assertTrue(cache.synchronize(level));
         Object value = cache.getOrCreate(() -> {
            created.incrementAndGet();
            return new Object();
         });
         assertNotSame(previous, value);
         assertFalse(cache.synchronize(level));
         assertSame(value, cache.getOrCreate(() -> fail("Recreated within one world")));
         previous = value;
      }
      assertEquals(1000, created.get());
      assertTrue(cache.synchronize(null));
      assertThrows(IllegalStateException.class, () -> cache.getOrCreate(Object::new));
      assertFalse(cache.synchronize(null));
   }

   @Test
   void equalButDistinctWorldsAreDifferentOwners() {
      var cache = new WorldScopedResource<Object>();
      Object first = new String("world");
      Object second = new String("world");
      assertEquals(first, second);
      cache.synchronize(first);
      Object value = cache.getOrCreate(Object::new);
      assertTrue(cache.synchronize(second));
      assertNotSame(value, cache.getOrCreate(Object::new));
   }

   @Test
   void failedCreationIsNotPublishedAndExplicitClearIsIdempotent() {
      var cache = new WorldScopedResource<Object>();
      Object level = new Object();
      cache.synchronize(level);
      assertThrows(IllegalStateException.class, () -> cache.getOrCreate(() -> {
         throw new IllegalStateException("registry unavailable");
      }));
      Object resource = cache.getOrCreate(Object::new);
      cache.clear();
      cache.clear();
      assertThrows(IllegalStateException.class, () -> cache.getOrCreate(Object::new));
      assertTrue(cache.synchronize(level));
      assertNotSame(resource, cache.getOrCreate(Object::new));
   }
}
