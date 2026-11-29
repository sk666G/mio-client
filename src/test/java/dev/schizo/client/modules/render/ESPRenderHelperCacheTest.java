package dev.schizo.client.modules.render;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ESPRenderHelperCacheTest {
   @Test
   void concurrentReservationsAdmitOneLookupAndPublishItsResult() throws Exception {
      ESPRenderHelper helper = new ESPRenderHelper(null);
      UUID owner = UUID.fromString("12345678-1234-5678-1234-567812345678");
      CountDownLatch start = new CountDownLatch(1);
      ExecutorService workers = Executors.newFixedThreadPool(8);
      List<Future<Boolean>> reservations = new ArrayList<>();
      try {
         for (int i = 0; i < 8; i++) {
            reservations.add(workers.submit(() -> {
               if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timed out");
               return helper.reserveOwnerLookup(owner);
            }));
         }
         start.countDown();
         int accepted = 0;
         for (Future<Boolean> reservation : reservations) {
            if (reservation.get(5, TimeUnit.SECONDS)) accepted++;
         }
         assertEquals(1, accepted);
         assertNull(helper.cachedOwnerName(owner));
         workers.submit(() -> helper.completeOwnerLookup(owner, "Example")).get(5, TimeUnit.SECONDS);
         assertEquals("Example", helper.cachedOwnerName(owner));
         assertFalse(helper.reserveOwnerLookup(owner));
         helper.rememberVisibleOwner(owner, "Other");
         assertEquals("Example", helper.cachedOwnerName(owner));
      } finally {
         start.countDown();
         workers.shutdownNow();
      }
   }
}
