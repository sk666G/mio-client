package dev.schizo.client.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SafeModePersistencePolicyTest {
   @Test
   void preservesBothModuleRegistriesDuringSafeMode() {
      assertTrue(SafeModePersistencePolicy.shouldPreserve(true, "modules.json"));
      assertTrue(SafeModePersistencePolicy.shouldPreserve(true, "hud.json"));
      assertFalse(SafeModePersistencePolicy.shouldPreserve(true, "stashfinder.json"));
   }

   @Test
   void normalSessionsCanPersistBothModuleRegistries() {
      assertFalse(SafeModePersistencePolicy.shouldPreserve(false, "modules.json"));
      assertFalse(SafeModePersistencePolicy.shouldPreserve(false, "hud.json"));
   }
}
