package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.MinecraftRunTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.Test;

class TaskSchedulerLifecycleTest {
   @Test
   void backgroundAdmissionIsBoundedAndCancellationDoesNotNeedMinecraftDispatch() throws Exception {
      TaskScheduler scheduler = new TaskScheduler(() -> true);
      var producer = Executors.newSingleThreadExecutor();
      Object owner = new Object();
      try {
         producer.submit(() -> {
            for (int cycle = 0; cycle < 3; cycle++) {
               for (int i = 0; i < BoundedCountdownTaskQueue.DEFAULT_CAPACITY; i++) {
                  assertTrue(scheduler.scheduleRunTickTask(owner, () -> fail("cancelled task")));
               }
               assertFalse(scheduler.scheduleRunTickTask(owner, () -> fail("rejected task")));
               assertEquals(BoundedCountdownTaskQueue.DEFAULT_CAPACITY, scheduler.snapshot().runTickQueued());
               assertEquals(BoundedCountdownTaskQueue.DEFAULT_CAPACITY, scheduler.cancelOwnedTasks(owner));
               assertEquals(0, scheduler.snapshot().totalOutstanding());
            }
         }).get(5, TimeUnit.SECONDS);

         AtomicInteger executed = new AtomicInteger();
         producer.submit(() -> assertTrue(scheduler.scheduleRunTickTask(owner, executed::incrementAndGet)))
            .get(5, TimeUnit.SECONDS);
         assertEquals(0, executed.get());
         ClientAccess.eventBus.post(new MinecraftDisconnectEvent());
         for (int i = 0; i < 4; i++) {
            ClientAccess.eventBus.post(new MinecraftRunTickEvent(true));
         }
         assertEquals(0, executed.get());
         assertEquals(0, scheduler.snapshot().totalOutstanding());

         producer.submit(() -> assertTrue(scheduler.scheduleRunTickTask(owner, executed::incrementAndGet)))
            .get(5, TimeUnit.SECONDS);
         ClientAccess.eventBus.post(new MinecraftRunTickEvent(true));
         ClientAccess.eventBus.post(new MinecraftRunTickEvent(true));
         assertEquals(0, executed.get());
         ClientAccess.eventBus.post(new MinecraftRunTickEvent(true));
         assertEquals(1, executed.get());
      } finally {
         scheduler.shutdown();
         producer.shutdownNow();
      }
   }

   @Test
   void unavailableClientDoesNotLeakReservedCapacity() {
      assertNull(Minecraft.getInstance());
      TaskScheduler scheduler = new TaskScheduler();
      try {
         assertFalse(scheduler.scheduleRotationTask(() -> fail("must not run"), 0));
         assertFalse(scheduler.scheduleRunTickTask(() -> fail("must not run")));
         assertEquals(0, scheduler.snapshot().totalOutstanding());
      } finally {
         scheduler.shutdown();
      }
   }

   @Test
   void explicitShutdownRejectsNewWorkWithoutMinecraftThreadAccess() {
      TaskScheduler scheduler = new TaskScheduler();
      try {
         assertTrue(ClientAccess.eventBus.hasListeners(MinecraftRunTickEvent.class));
         scheduler.shutdown();
         scheduler.shutdown();
         assertFalse(ClientAccess.eventBus.hasListeners(MinecraftRunTickEvent.class));

         assertFalse(scheduler.scheduleRotationTask(() -> fail("must not run"), 0));
         assertFalse(scheduler.scheduleRunTickTask(() -> fail("must not run")));

         TaskScheduler.Snapshot snapshot = scheduler.snapshot();
         assertEquals(0, snapshot.totalQueued());
         assertEquals(0, snapshot.totalOutstanding());
      } finally {
         ClientAccess.eventBus.unsubscribe(scheduler);
      }
   }
}
