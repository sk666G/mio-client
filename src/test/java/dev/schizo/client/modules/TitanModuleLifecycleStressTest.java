package dev.schizo.client.modules;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.EventHandler;
import org.junit.jupiter.api.Test;

/** Cross-module dispatch and configuration lifecycle stress, without a live server. */
class TitanModuleLifecycleStressTest {
   @Test
   void repeatedConfigurationTransitionsKeepTwoSubscribersIndependent() {
      ProbeModule first = new ProbeModule("TitanStressFirst");
      ProbeModule second = new ProbeModule("TitanStressSecond");
      int firstExpected = 0;
      int secondExpected = 0;
      try {
         for (int cycle = 0; cycle < 128; cycle++) {
            boolean firstEnabled = (cycle & 1) == 0;
            boolean secondEnabled = (cycle & 2) == 0;
            applyState(first, firstEnabled);
            applyState(second, secondEnabled);
            // Reapplying the identical persisted state must be idempotent.
            applyState(first, firstEnabled);
            applyState(second, secondEnabled);
            ClientAccess.eventBus.post(new ProbeEvent());
            if (firstEnabled) firstExpected++;
            if (secondEnabled) secondExpected++;
            assertEquals(firstExpected, first.calls, "first dispatch at cycle " + cycle);
            assertEquals(secondExpected, second.calls, "second dispatch at cycle " + cycle);
            assertEquals(firstEnabled || secondEnabled,
               ClientAccess.eventBus.hasListeners(ProbeEvent.class), "subscriber presence at cycle " + cycle);
         }
      } finally {
         try {
            first.disable();
         } finally {
            second.disable();
         }
      }
      ClientAccess.eventBus.post(new ProbeEvent());
      assertEquals(firstExpected, first.calls);
      assertEquals(secondExpected, second.calls);
      assertFalse(ClientAccess.eventBus.hasListeners(ProbeEvent.class));
   }

   @Test
   void failedActivationCanBeRetriedWithoutDuplicateDispatch() {
      ProbeModule module = new ProbeModule("TitanStressRetry");
      try {
         for (int cycle = 0; cycle < 16; cycle++) {
            module.failEnable = true;
            assertThrows(IllegalStateException.class, module::enable, "cycle " + cycle);
            assertFalse(module.isToggled());
            assertFalse(ClientAccess.eventBus.hasListeners(ProbeEvent.class));
            ClientAccess.eventBus.post(new ProbeEvent());
            assertEquals(cycle, module.calls);
            module.failEnable = false;
            module.enable();
            module.enable();
            assertTrue(module.isToggled());
            ClientAccess.eventBus.post(new ProbeEvent());
            assertEquals(cycle + 1, module.calls);
            module.disable();
            module.disable();
            assertFalse(ClientAccess.eventBus.hasListeners(ProbeEvent.class));
         }
      } finally {
         module.failEnable = false;
         module.disable();
      }
   }

   private static void applyState(ProbeModule module, boolean enabled) {
      var desired = module.toJson().getAsJsonObject();
      desired.addProperty("enabled", enabled);
      module.fromJson(desired);
      assertTrue(module.getLastConfigLoadIssues().isEmpty());
      assertEquals(enabled, module.isToggled());
      assertEquals(desired, module.toJson());
   }

   private static final class ProbeEvent {}

   private static final class ProbeModule extends Module {
      private int calls;
      private boolean failEnable;

      ProbeModule(String name) {
         super(name, "Local regression probe", ModuleCategory.MISC);
      }

      @Override public void onEnable() {
         if (failEnable) throw new IllegalStateException("Intentional TITAN activation failure");
      }

      @EventHandler private void onProbe(ProbeEvent event) {
         calls++;
      }
   }
}
