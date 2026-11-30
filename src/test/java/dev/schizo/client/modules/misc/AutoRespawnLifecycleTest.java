package dev.schizo.client.modules.misc;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

class AutoRespawnLifecycleTest {
   @Test
   void queuedPacketWorkRequiresSameEnabledLifecycleGeneration() {
      assertTrue(AutoRespawnModule.ownsQueuedPacketAction(true, 5L, 5L));
      assertFalse(AutoRespawnModule.ownsQueuedPacketAction(false, 5L, 5L));
      assertFalse(AutoRespawnModule.ownsQueuedPacketAction(true, 5L, 6L));
   }

   @Test
   void concurrentLifecycleTransitionsDoNotLoseInvalidations() throws Exception {
      AutoRespawnModule module = new AutoRespawnModule();
      int transitions = 10_000;
      var start = new CountDownLatch(1);
      try (var workers = Executors.newFixedThreadPool(2)) {
         var enabling = workers.submit(() -> {
            start.await();
            for (int i = 0; i < transitions; i++) module.onEnable();
            return null;
         });
         var disabling = workers.submit(() -> {
            start.await();
            for (int i = 0; i < transitions; i++) module.onDisable();
            return null;
         });
         start.countDown();
         enabling.get(10, TimeUnit.SECONDS);
         disabling.get(10, TimeUnit.SECONDS);
      }
      assertEquals(2L * transitions, module.lifecycleGeneration());
      assertFalse(AutoRespawnModule.ownsQueuedPacketAction(true, 0, module.lifecycleGeneration()));
   }
}
