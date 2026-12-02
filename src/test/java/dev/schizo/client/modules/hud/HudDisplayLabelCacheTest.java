package dev.schizo.client.modules.hud;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class HudDisplayLabelCacheTest {
   @Test void equalStringsReuseDisplayAcrossRefreshes() {
      var creations = new AtomicInteger();
      var cache = new HudListWork.LabelCache<Object>(label -> {
         creations.incrementAndGet();
         return new Object();
      });
      Object first = cache.get("SPACE");
      for (int i = 0; i < 1000; i++) {
         assertSame(first, cache.get(new String("SPACE")));
      }
      assertEquals(1, creations.get());
      Object next = cache.get("Z");
      assertNotSame(first, next);
      assertSame(next, cache.get(new String("Z")));
      assertEquals(2, creations.get());
   }

   @Test void failedCreationDoesNotPublishNewLabel() {
      var cache = new HudListWork.LabelCache<Object>(label -> {
         if ("bad".equals(label)) throw new IllegalStateException("test");
         return new Object();
      });
      Object previous = cache.get("A");
      assertThrows(IllegalStateException.class, () -> cache.get("bad"));
      assertSame(previous, cache.get("A"));
      assertThrows(IllegalStateException.class, () -> cache.get("bad"));
   }
}
