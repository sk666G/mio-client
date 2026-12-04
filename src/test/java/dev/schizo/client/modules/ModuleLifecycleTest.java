package dev.schizo.client.modules;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.managers.InputOverrideManager;
import java.lang.reflect.Field;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.ModuleToggleEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ModuleLifecycleTest {
   @Test
   void enabledStateIsVolatileForCrossThreadLifecycleGuards() throws Exception {
      var enabled = Module.class.getDeclaredField("enabled");
      assertTrue(java.lang.reflect.Modifier.isVolatile(enabled.getModifiers()));
      var generation = Module.class.getDeclaredField("lifecycleGeneration");
      assertTrue(java.lang.reflect.Modifier.isVolatile(generation.getModifiers()));
   }

   @Test
   void failedSubscriptionRestoresDisabledStateAndAllowsRetry() {
      TestModule module = new TestModule();
      AtomicInteger priorityCalls = new AtomicInteger();
      dev.schizo.client.events.bus.EventListener poison = new dev.schizo.client.events.bus.EventListener() {
         public boolean isStatic() { return false; }
         public Class<?> getEventType() { return ProbeEvent.class; }
         public int getPriority() { return 0; }
         public boolean equals(Object other) {
            if (other == this) return true;
            priorityCalls.incrementAndGet();
            throw new IllegalStateException("listener comparison failure");
         }
         public void call(Object event) {}
      };
      ClientAccess.eventBus.subscribeListener(poison);
      try {
         assertThrows(IllegalStateException.class, module::enable);
         assertFalse(module.isToggled());
         assertEquals(0, module.enableCalls.get());
      } finally {
         ClientAccess.eventBus.unsubscribeListener(poison);
      }
      module.enable();
      try {
         ClientAccess.eventBus.post(new ProbeEvent());
         assertEquals(1, module.eventCalls.get());
      } finally {
         module.disable();
      }
   }

   @Test
   void failedSubscriptionReleasesOwnedInputWithoutClearingOtherOwners() throws Exception {
      InputOverrideManager previous = ClientContext.inputOverrides;
      InputOverrideManager manager = new InputOverrideManager();
      TestModule module = new TestModule();
      Object otherOwner = new Object();
      IllegalStateException failure = new IllegalStateException("listener registration failure");
      dev.schizo.client.events.bus.EventListener poison = new dev.schizo.client.events.bus.EventListener() {
         public boolean isStatic() { return false; }
         public Class<?> getEventType() { return ProbeEvent.class; }
         public int getPriority() { return 0; }
         public boolean equals(Object other) {
            if (other == this) return true;
            manager.requestJump(module, true);
            throw failure;
         }
         public void call(Object event) {}
      };
      ClientContext.inputOverrides = manager;
      ClientAccess.eventBus.subscribeListener(poison);
      try {
         manager.requestForward(otherOwner, true);
         assertSame(failure, assertThrows(IllegalStateException.class, module::enable));
         assertFalse(module.isToggled());
         assertFalse(isPending(manager, "pendingJump"));
         assertTrue(isPending(manager, "pendingForward"));
         assertEquals(0, module.enableCalls.get());
      } finally {
         ClientAccess.eventBus.unsubscribeListener(poison);
         if (module.isToggled()) module.disable();
         manager.clearRequests(otherOwner);
         ClientContext.inputOverrides = previous;
         ClientAccess.eventBus.unsubscribe(manager);
      }
   }

   @Test
   void selfDisableDuringToggleDoesNotRunEnableHookAfterCleanup() {
      TestModule module = new TestModule();
      module.disableOnToggle = true;

      module.enable();

      assertFalse(module.isToggled());
      assertEquals(0, module.enableCalls.get());
      assertEquals(1, module.disableCalls.get());
      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void failedEnableRollsBackSubscriptionAndRunsCleanup() {
      TestModule module = new TestModule();
      module.failEnable = true;

      assertThrows(IllegalStateException.class, module::enable);
      assertFalse(module.isToggled());
      assertEquals(2, module.toggleCalls.get());
      assertFalse(module.lastToggleState);
      assertEquals(1, module.disableCalls.get());
      assertFalse(module.toggledDuringDisable);

      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void cleanupFailureIsSuppressedOnOriginalEnableFailure() {
      TestModule module = new TestModule();
      module.failEnable = true;
      module.failDisable = true;

      IllegalStateException failure = assertThrows(IllegalStateException.class, module::enable);
      assertEquals("enable failure", failure.getMessage());
      assertEquals(1, failure.getSuppressed().length);
      assertEquals("disable failure", failure.getSuppressed()[0].getMessage());
      assertFalse(module.isToggled());
      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void failedEnablePublishesDisabledRollbackState() {
      TestModule module = new TestModule();
      module.failEnable = true;
      RecordingToggleObserver observer = new RecordingToggleObserver(module);
      ClientAccess.eventBus.subscribe(observer);
      try {
         assertThrows(IllegalStateException.class, module::enable);
         assertEquals(List.of(true, false), observer.states);
      } finally {
         ClientAccess.eventBus.unsubscribe(observer);
      }
   }

   @Test
   void toggleNotificationFailureStillRunsLocalToggleHookAndRollsBackEnable() {
      TestModule module = new TestModule();
      FailingToggleObserver observer = new FailingToggleObserver();
      ClientAccess.eventBus.subscribe(observer);
      try {
         assertThrows(IllegalStateException.class, module::enable);
         assertFalse(module.isToggled());
         assertEquals(2, module.toggleCalls.get());
         assertFalse(module.lastToggleState);
         assertEquals(0, module.enableCalls.get());
         assertEquals(0, module.disableCalls.get());
      } finally {
         ClientAccess.eventBus.unsubscribe(observer);
      }
   }


   @Test
   void failedLocalToggleHookRunsCleanupAndUnsubscribes() {
      TestModule module = new TestModule();
      module.failToggle = true;

      assertThrows(IllegalStateException.class, module::enable);
      assertFalse(module.isToggled());
      assertEquals(2, module.toggleCalls.get());
      assertFalse(module.lastToggleState);
      assertEquals(0, module.enableCalls.get());
      assertEquals(0, module.disableCalls.get());

      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void toggleNotificationFailureStillRunsDisableHooks() {
      TestModule module = new TestModule();
      module.enable();
      FailingToggleObserver observer = new FailingToggleObserver();
      ClientAccess.eventBus.subscribe(observer);
      try {
         assertThrows(IllegalStateException.class, module::disable);
         assertFalse(module.isToggled());
         assertEquals(2, module.toggleCalls.get());
         assertEquals(1, module.disableCalls.get());
      } finally {
         ClientAccess.eventBus.unsubscribe(observer);
      }
   }

   @Test
   void failedDisableStillLeavesModuleDisabledAndUnsubscribed() {
      TestModule module = new TestModule();
      module.enable();
      module.failDisable = true;

      assertThrows(IllegalStateException.class, module::disable);
      assertFalse(module.isToggled());

      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void disableClearsModuleOwnedPendingInput() throws Exception {
      InputOverrideManager previous = ClientContext.inputOverrides;
      InputOverrideManager manager = new InputOverrideManager();
      TestModule module = new TestModule();
      ClientContext.inputOverrides = manager;
      try {
         module.enable();
         manager.requestJump(module, true);
         manager.requestForward(module, true);

         module.disable();

         assertFalse(isPending(manager, "pendingJump"));
         assertFalse(isPending(manager, "pendingForward"));
      } finally {
         if (module.isToggled()) {
            module.disable();
         }
         ClientContext.inputOverrides = previous;
         ClientAccess.eventBus.unsubscribe(manager);
      }
   }

   @Test
   void failedEnableRollbackClearsModuleOwnedPendingInput() throws Exception {
      InputOverrideManager previous = ClientContext.inputOverrides;
      InputOverrideManager manager = new InputOverrideManager();
      TestModule module = new TestModule();
      module.requestInputOnEnable = true;
      module.failEnable = true;
      ClientContext.inputOverrides = manager;
      try {
         assertThrows(IllegalStateException.class, module::enable);

         assertFalse(isPending(manager, "pendingJump"));
         assertFalse(isPending(manager, "pendingForward"));
      } finally {
         ClientContext.inputOverrides = previous;
         ClientAccess.eventBus.unsubscribe(manager);
      }
   }

   @Test
   void selfDisableDuringEnableReleasesResourcesAcquiredAfterRequest() {
      TestModule module = new TestModule();
      module.disableOnEnable = true;
      module.enable();
      assertFalse(module.isToggled());
      assertFalse(module.resourceAcquired);
      assertEquals(1, module.enableCalls.get());
      assertEquals(1, module.disableCalls.get());
      assertFalse(module.toggledDuringDisable);
      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
   }

   @Test
   void selfDisableThenEnableFailureCleansUpExactlyOnce() {
      TestModule module = new TestModule();
      module.disableOnEnable = true;
      module.failEnable = true;
      assertEquals("enable failure", assertThrows(IllegalStateException.class, module::enable).getMessage());
      assertFalse(module.isToggled());
      assertFalse(module.resourceAcquired);
      assertEquals(1, module.disableCalls.get());
      assertEquals(2, module.toggleCalls.get());
   }

   @Test
   void disableHookCannotReenterActivation() {
      TestModule module = new TestModule();
      module.enableOnDisable = true;
      module.enable();
      module.disable();
      assertFalse(module.isToggled());
      assertEquals(1, module.enableCalls.get());
      assertEquals(1, module.disableCalls.get());
      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(0, module.eventCalls.get());
      module.enable();
      try {
         assertTrue(module.isToggled());
         assertEquals(2, module.enableCalls.get());
      } finally {
         module.disable();
      }
   }

   @Test
   void rollbackHookCannotReenterActivationEvenWhenItThrows() {
      TestModule module = new TestModule();
      module.failEnable = true;
      module.enableOnDisable = true;
      module.failDisable = true;
      IllegalStateException failure = assertThrows(IllegalStateException.class, module::enable);
      assertEquals("enable failure", failure.getMessage());
      assertEquals("disable failure", failure.getSuppressed()[0].getMessage());
      assertFalse(module.isToggled());
      assertEquals(1, module.enableCalls.get());
      assertEquals(1, module.disableCalls.get());
      module.failEnable = false;
      module.failDisable = false;
      module.enable();
      try {
         assertTrue(module.isToggled());
      } finally {
         module.disable();
      }
   }

   @Test
   void disableNotificationCannotReactivateBeforeCleanup() {
      TestModule module = new TestModule();
      Object observer = new Object() {
         @EventHandler
         private void onToggle(ModuleToggleEvent event) {
            if (event.getModule() == module && !module.isToggled()) module.enable();
         }
      };
      ClientAccess.eventBus.subscribe(observer);
      try {
         module.enable();
         module.disable();
         assertFalse(module.isToggled());
         assertEquals(1, module.enableCalls.get());
         assertEquals(1, module.disableCalls.get());
      } finally {
         ClientAccess.eventBus.unsubscribe(observer);
         if (module.isToggled()) module.disable();
      }
   }

   @Test
   void failedDisableNotificationDoesNotStarveLaterCleanupObservers() {
      TestModule module = new TestModule();
      module.enable();
      Object failing = new Object() {
         @EventHandler(priority = 100)
         private void onToggle(ModuleToggleEvent event) {
            if (event.getModule() == module) throw new IllegalStateException("observer failure");
         }
      };
      RecordingToggleObserver later = new RecordingToggleObserver(module);
      ClientAccess.eventBus.subscribe(failing);
      ClientAccess.eventBus.subscribe(later);
      try {
         assertThrows(IllegalStateException.class, module::disable);
         assertEquals(List.of(false), later.states);
         assertEquals(1, module.disableCalls.get());
         assertFalse(module.isToggled());
      } finally {
         ClientAccess.eventBus.unsubscribe(failing);
         ClientAccess.eventBus.unsubscribe(later);
      }
   }

   @Test
   void repeatedActivationAndShutdownDoNotDuplicateSubscriptions() {
      TestModule module = new TestModule();
      try {
         for (int i = 0; i < 100; i++) {
            module.enable();
            module.enable();
            ClientAccess.eventBus.post(new ProbeEvent());
            module.disable();
            module.disable();
            ClientAccess.eventBus.post(new ProbeEvent());
            assertFalse(module.isToggled());
            assertEquals(i + 1, module.eventCalls.get());
            assertEquals(i + 1, module.enableCalls.get());
            assertEquals(i + 1, module.disableCalls.get());
         }
      } finally {
         if (module.isToggled()) module.disable();
      }
   }

   private static boolean isPending(InputOverrideManager manager, String fieldName) throws Exception {
      Field pendingField = InputOverrideManager.class.getDeclaredField(fieldName);
      pendingField.setAccessible(true);
      Object pendingValue = pendingField.get(manager);

      Field pending = pendingValue.getClass().getSuperclass().getDeclaredField("pending");
      pending.setAccessible(true);
      return pending.getBoolean(pendingValue);
   }

   private static final class ProbeEvent {
   }

   private static final class RecordingToggleObserver {
      private final Module target;
      private final List<Boolean> states = new ArrayList<>();

      private RecordingToggleObserver(Module target) {
         this.target = target;
      }

      @EventHandler
      private void onToggle(ModuleToggleEvent event) {
         if (event.getModule() == this.target) {
            this.states.add(event.getModule().isToggled());
         }
      }
   }

   private static final class FailingToggleObserver {
      @EventHandler
      private void onToggle(ModuleToggleEvent event) {
         throw new IllegalStateException("observer failure");
      }
   }

   private static final class TestModule extends Module {
      private final AtomicInteger eventCalls = new AtomicInteger();
      private final AtomicInteger toggleCalls = new AtomicInteger();
      private final AtomicInteger enableCalls = new AtomicInteger();
      private final AtomicInteger disableCalls = new AtomicInteger();
      private boolean failToggle;
      private boolean failEnable;
      private boolean failDisable;
      private boolean disableOnToggle;
      private boolean disableOnEnable;
      private boolean enableOnDisable;
      private boolean resourceAcquired;
      private boolean requestInputOnEnable;
      private boolean lastToggleState;
      private boolean toggledDuringDisable;

      private TestModule() {
         super("LifecycleTest", "Lifecycle regression test", ModuleCategory.MISC);
      }

      @Override
      public void onToggle() {
         this.toggleCalls.incrementAndGet();
         this.lastToggleState = this.isToggled();
         if (this.disableOnToggle && this.isToggled()) {
            this.disable();
         }
         if (this.failToggle) {
            throw new IllegalStateException("toggle failure");
         }
      }

      @Override
      public void onEnable() {
         this.enableCalls.incrementAndGet();
         if (this.disableOnEnable) this.disable();
         this.resourceAcquired = true;
         if (this.requestInputOnEnable) {
            ClientContext.inputOverrides.requestJump(this, true);
            ClientContext.inputOverrides.requestForward(this, true);
         }
         if (this.failEnable) {
            throw new IllegalStateException("enable failure");
         }
      }

      @Override
      public void onDisable() {
         this.disableCalls.incrementAndGet();
         this.toggledDuringDisable = this.isToggled();
         this.resourceAcquired = false;
         if (this.enableOnDisable) this.enable();
         if (this.failDisable) {
            throw new IllegalStateException("disable failure");
         }
      }

      @EventHandler
      private void onProbe(ProbeEvent event) {
         this.eventCalls.incrementAndGet();
      }
   }
}
