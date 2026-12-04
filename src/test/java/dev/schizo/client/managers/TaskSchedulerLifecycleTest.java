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
   void moduleOwnedWorkRequiresTheSameActiveGeneration() {
      TestModule module = new TestModule();
      assertFalse(TaskScheduler.ownsTask(module, module.getLifecycleGeneration()));

      module.enable();
      long firstGeneration = module.getLifecycleGeneration();
      assertTrue(TaskScheduler.ownsTask(module, firstGeneration));

      module.disable();
      assertFalse(TaskScheduler.ownsTask(module, firstGeneration));
      module.enable();
      try {
         assertTrue(TaskScheduler.ownsTask(module, module.getLifecycleGeneration()));
         assertFalse(TaskScheduler.ownsTask(module, firstGeneration));
      } finally {
         module.disable();
      }
   }

   private static final class TestModule extends dev.schizo.client.modules.Module {
      private TestModule() {
         super("SchedulerLifecycleTest", dev.schizo.client.modules.ModuleCategory.MISC);
      }
   }

   @Test
   void failedSubscriptionCancelsQueuedAndReservedWorkForOnlyItsOwner() throws Exception {
      var previous = dev.schizo.client.ClientContext.taskScheduler;
      TaskScheduler scheduler = new TaskScheduler();
      var rotation = taskQueue(scheduler, "rotationTasks");
      var ticks = taskQueue(scheduler, "runTickTasks");
      var module = new SubscriptionFailureModule();
      Object unrelated = new Object();
      var unrelatedRuns = new java.util.concurrent.atomic.AtomicInteger();
      var otherRotation = rotation.reserve(unrelated, unrelatedRuns::incrementAndGet, 0);
      var otherTick = ticks.reserve(unrelated, unrelatedRuns::incrementAndGet, 0);
      assertTrue(rotation.enqueue(otherRotation));
      assertTrue(ticks.enqueue(otherTick));
      IllegalStateException expected = new IllegalStateException("subscription failed");
      BoundedCountdownTaskQueue.Reservation[] reserved = new BoundedCountdownTaskQueue.Reservation[1];
      var listener = new dev.schizo.client.events.bus.EventListener() {
         @Override public boolean isStatic() { return false; }
         @Override public Class<?> getEventType() { return SubscriptionProbe.class; }
         @Override public int getPriority() { return 0; }
         @Override public void call(Object event) {}
         @Override public boolean equals(Object other) {
            if (other == this) return true;
            var queued = rotation.reserve(module, () -> fail("failed activation's task ran"), 0);
            assertNotNull(queued);
            assertTrue(rotation.enqueue(queued));
            reserved[0] = ticks.reserve(module, () -> fail("failed activation's reservation ran"), 0);
            assertNotNull(reserved[0]);
            throw expected;
         }
      };
      dev.schizo.client.ClientContext.taskScheduler = scheduler;
      ClientAccess.eventBus.subscribeListener(listener);
      try {
         assertSame(expected, assertThrows(IllegalStateException.class, module::enable));
         assertFalse(module.isToggled());
         assertNotNull(reserved[0]);
         assertFalse(ticks.enqueue(reserved[0]), "Cancelled handoff must not resurrect");
         assertEquals(2, scheduler.snapshot().totalOutstanding());
         assertEquals(2, scheduler.snapshot().totalQueued());
         for (int i = 0; i < 3; i++) {
            rotation.runPass(failure -> fail(failure));
            ticks.runPass(failure -> fail(failure));
         }
         assertEquals(2, unrelatedRuns.get());
         assertEquals(0, scheduler.snapshot().totalOutstanding());
      } finally {
         ClientAccess.eventBus.unsubscribeListener(listener);
         try {
            if (module.isToggled()) module.disable();
         } finally {
            dev.schizo.client.ClientContext.taskScheduler = previous;
            scheduler.shutdown();
         }
      }
   }

   // Exercise actual scheduler reservations without needing a live Minecraft
   // singleton or adding a production-only testing entry point.
   private static BoundedCountdownTaskQueue taskQueue(TaskScheduler scheduler, String fieldName)
      throws ReflectiveOperationException {
      var queueField = TaskScheduler.class.getDeclaredField(fieldName);
      queueField.setAccessible(true);
      Object clientQueue = queueField.get(scheduler);
      var tasksField = clientQueue.getClass().getDeclaredField("tasks");
      tasksField.setAccessible(true);
      return (BoundedCountdownTaskQueue) tasksField.get(clientQueue);
   }

   private static final class SubscriptionProbe {}

   private static final class SubscriptionFailureModule extends dev.schizo.client.modules.Module {
      SubscriptionFailureModule() {
         super("SubscriptionFailureTest", dev.schizo.client.modules.ModuleCategory.MISC);
      }

      @dev.schizo.client.events.EventHandler
      private void onProbe(SubscriptionProbe event) {}
   }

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
   void changedActivationDuringAdmissionCannotLeaveStaleQueuedWork() {
      var previous = dev.schizo.client.ClientContext.taskScheduler;
      TestModule module = new TestModule();
      var calls = new AtomicInteger();
      var availabilityChecks = new AtomicInteger();
      TaskScheduler scheduler = new TaskScheduler(() -> {
         if (availabilityChecks.getAndIncrement() == 0) {
            module.disable();
            module.enable();
         }
         return true;
      });
      dev.schizo.client.ClientContext.taskScheduler = scheduler;
      try {
         module.enable();
         long original = module.getLifecycleGeneration();
         assertFalse(scheduler.scheduleRunTickTask(module, () -> fail("stale activation task")));
         assertNotEquals(original, module.getLifecycleGeneration());
         assertTrue(module.isToggled());
         assertEquals(0, scheduler.snapshot().totalOutstanding());
         assertTrue(scheduler.scheduleRunTickTask(module, calls::incrementAndGet));
         assertEquals(0, calls.get());
         for (int i = 0; i < 3; i++) {
            ClientAccess.eventBus.post(new MinecraftRunTickEvent(true));
         }
         assertEquals(1, calls.get());
         assertEquals(0, scheduler.snapshot().totalOutstanding());
      } finally {
         try {
            if (module.isToggled()) module.disable();
         } finally {
            dev.schizo.client.ClientContext.taskScheduler = previous;
            scheduler.shutdown();
         }
      }
   }

   @Test
   void disabledModuleCannotConsumeSchedulerCapacity() {
      TaskScheduler scheduler = new TaskScheduler(() -> true);
      TestModule module = new TestModule();
      try {
         assertFalse(scheduler.scheduleRotationTask(module, () -> fail("disabled owner"), 0));
         assertFalse(scheduler.scheduleRunTickTask(module, () -> fail("disabled owner")));
         assertEquals(0, scheduler.snapshot().totalOutstanding());
      } finally {
         scheduler.shutdown();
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
