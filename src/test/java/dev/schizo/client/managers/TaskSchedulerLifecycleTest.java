package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.MinecraftRunTickEvent;
import net.minecraft.client.Minecraft;
import org.junit.jupiter.api.Test;

class TaskSchedulerLifecycleTest {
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
