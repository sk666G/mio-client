package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import org.junit.jupiter.api.Test;

class ModuleClassIndexTest {
   @Test
   void rejectedRegistrationDoesNotPopulateClassLookup() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      TestModule rejected = new TestModule();

      assertFalse(ModuleClassIndex.cacheSuccessfulRegistration(index, rejected, false));
      assertNull(index.get(TestModule.class));
   }

   @Test
   void successfulRegistrationPopulatesClassLookup() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      TestModule registered = new TestModule();

      assertTrue(ModuleClassIndex.cacheSuccessfulRegistration(index, registered, true));
      assertSame(registered, index.get(TestModule.class));
   }

   @Test
   void rejectedDuplicateDoesNotReplaceTheExistingClassEntry() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      TestModule existing = new TestModule();
      TestModule duplicate = new TestModule();
      index.put(TestModule.class, existing);

      assertFalse(ModuleClassIndex.cacheSuccessfulRegistration(index, duplicate, false));
      assertSame(existing, index.get(TestModule.class));
   }

   @Test
   void unregisterRemovesTheRegistryEntryAndMatchingCacheValue() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      List<TestModule> entries = new ArrayList<>();
      TestModule registered = new TestModule();
      entries.add(registered);
      index.put(TestModule.class, registered);

      assertTrue(ModuleClassIndex.unregister(entries, index, registered));
      assertTrue(entries.isEmpty());
      assertNull(index.get(TestModule.class));
   }

   @Test
   void permanentModulesCannotBeUnregisteredBecauseTheyCannotBeDisabled() {
      assertFalse(ModuleRegistry.canUnregister(new TestPermanentModule()));
      assertTrue(ModuleRegistry.canUnregister(new TestModule()));
      assertFalse(ModuleRegistry.canUnregister(null));
   }

   @Test
   void unregisterDisablesActiveModuleBeforeRemovingItsRegistryEntry() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      List<TestModule> entries = new ArrayList<>();
      TestModule registered = new TestModule();
      entries.add(registered);
      index.put(TestModule.class, registered);
      registered.enable();

      assertTrue(ModuleClassIndex.unregister(entries, index, registered, Module::disable));

      assertFalse(registered.isToggled());
      assertEquals(1, registered.disableCalls.get());
      assertTrue(entries.isEmpty());
      assertNull(index.get(TestModule.class));
   }

   @Test
   void failedModuleCleanupPreservesRegistryEntryForDiagnosis() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      List<TestModule> entries = new ArrayList<>();
      TestModule registered = new TestModule();
      registered.failDisable = true;
      entries.add(registered);
      index.put(TestModule.class, registered);
      registered.enable();

      assertThrows(
         IllegalStateException.class,
         () -> ModuleClassIndex.unregister(entries, index, registered, Module::disable)
      );

      assertFalse(registered.isToggled());
      assertEquals(1, registered.disableCalls.get());
      assertEquals(List.of(registered), entries);
      assertSame(registered, index.get(TestModule.class));
   }

   @Test
   void unregisteringAnAbsentInstanceLeavesTheExistingCacheEntryUntouched() {
      Map<Class<?>, TestModule> index = new HashMap<>();
      List<TestModule> entries = new ArrayList<>();
      TestModule registered = new TestModule();
      index.put(TestModule.class, registered);

      assertFalse(ModuleClassIndex.unregister(entries, index, registered));
      assertSame(registered, index.get(TestModule.class));
   }

   private static final class TestPermanentModule extends dev.schizo.client.modules.PermanentModule {
      private TestPermanentModule() {
         super("PermanentIndexTest", "permanent registry lifecycle test", ModuleCategory.MISC);
      }
   }

   private static final class TestModule extends Module {
      private final AtomicInteger disableCalls = new AtomicInteger();
      private boolean failDisable;

      private TestModule() {
         super("ModuleClassIndexTest", "registry lifecycle test", ModuleCategory.MISC);
      }

      @Override
      public void onDisable() {
         this.disableCalls.incrementAndGet();
         if (this.failDisable) {
            throw new IllegalStateException("cleanup failed");
         }
      }
   }
}
