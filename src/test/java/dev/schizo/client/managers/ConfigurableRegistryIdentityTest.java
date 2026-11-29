package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConfigurableRegistryIdentityTest {
   @Test
   void normalizesNestedNamesAcrossPathSeparatorsAndCase() {
      assertEquals("nested/profile.json",
         ConfigurableRegistry.normalizeConfigIdentity("nested\\profile.json"));
      assertEquals("nested/profile.json",
         ConfigurableRegistry.normalizeConfigIdentity("NESTED/profile.json"));
   }

   @Test
   void rejectsAbsoluteTraversalAndNonJsonNames() {
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("../profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("../../nested/profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("..\\nested\\profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("nested/../profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("C:\\profiles\\profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("/profiles/profile.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.normalizeConfigIdentity("profile.txt"));
   }

   @Test
   void rejectsDuplicateIdentitiesEvenWhenCaseOrSeparatorDiffers() {
      Set<String> identities = new HashSet<>();
      ConfigurableRegistry.registerConfigIdentity(identities, "Modules.json");

      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.registerConfigIdentity(identities, "modules.json"));
      assertThrows(IllegalStateException.class,
         () -> ConfigurableRegistry.registerConfigIdentity(identities, "MODULES.json"));
   }
}
