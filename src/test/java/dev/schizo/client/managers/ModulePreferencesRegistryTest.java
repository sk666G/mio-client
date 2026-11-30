package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.config.ModuleQuickAccessState;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

class ModulePreferencesRegistryTest {
   @Test
   void malformedVersionedRootPreservesExistingPreferences() throws Exception {
      ModulePreferencesRegistry registry = new ModulePreferencesRegistry();
      try {
         ModuleQuickAccessState state = stateOf(registry);
         state.addFavorite("KeepFavorite");
         state.recordRecentlyUsed("KeepRecent");

         JsonObject truncated = new JsonObject();
         truncated.addProperty("version", ModulePreferencesRegistry.CURRENT_SCHEMA_VERSION);

         registry.fromJson(truncated);

         assertEquals(java.util.List.of("KeepFavorite"), registry.getFavorites());
         assertEquals(java.util.List.of("KeepRecent"), registry.getRecentlyUsed());
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void earlyLoadWithoutModuleRegistryPreservesExistingPreferences() throws Exception {
      ModulePreferencesRegistry registry = new ModulePreferencesRegistry();
      ModuleRegistry previousRegistry = ClientContext.moduleRegistry;
      try {
         ModuleQuickAccessState state = stateOf(registry);
         state.addFavorite("KeepFavorite");
         state.recordRecentlyUsed("KeepRecent");

         JsonObject root = new JsonObject();
         root.addProperty("version", ModulePreferencesRegistry.CURRENT_SCHEMA_VERSION);
         root.add("favorites", new JsonArray());
         root.add("recent", new JsonArray());

         ClientContext.moduleRegistry = null;
         registry.fromJson(root);

         assertEquals(java.util.List.of("KeepFavorite"), registry.getFavorites());
         assertEquals(java.util.List.of("KeepRecent"), registry.getRecentlyUsed());
      } finally {
         ClientContext.moduleRegistry = previousRegistry;
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void diskLoadValidationRejectsMalformedDocumentWithoutChangingLivePreferences() throws Exception {
      ModulePreferencesRegistry registry = new ModulePreferencesRegistry();
      try {
         stateOf(registry).addFavorite("KeepFavorite");
         stateOf(registry).recordRecentlyUsed("KeepRecent");
         JsonObject truncated = new JsonObject();
         truncated.addProperty("version", ModulePreferencesRegistry.CURRENT_SCHEMA_VERSION);
         var gate = new dev.schizo.client.config.ConfigurationSaveGate();
         assertThrows(IllegalArgumentException.class,
            () -> gate.loadAndProtectOnFailure(registry.getConfigName(),
               () -> registry.validateForLoad(truncated)));
         assertTrue(gate.isSaveSuspended(registry.getConfigName()));
         assertFalse(gate.isSaveSuspended("other.json"));
         assertEquals(java.util.List.of("KeepFavorite"), registry.getFavorites());
         assertEquals(java.util.List.of("KeepRecent"), registry.getRecentlyUsed());
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void diskLoadValidationRejectsUnavailableRegistryWithoutChangingLivePreferences() throws Exception {
      ModulePreferencesRegistry registry = new ModulePreferencesRegistry();
      ModuleRegistry previousRegistry = ClientContext.moduleRegistry;
      try {
         stateOf(registry).addFavorite("KeepFavorite");
         JsonObject document = new JsonObject();
         document.addProperty("version", ModulePreferencesRegistry.CURRENT_SCHEMA_VERSION);
         document.add("favorites", new JsonArray());
         document.add("recent", new JsonArray());
         ClientContext.moduleRegistry = null;
         var gate = new dev.schizo.client.config.ConfigurationSaveGate();
         assertThrows(IllegalStateException.class,
            () -> gate.loadAndProtectOnFailure(registry.getConfigName(),
               () -> registry.validateForLoad(document)));
         assertTrue(gate.isSaveSuspended(registry.getConfigName()));
         assertEquals(java.util.List.of("KeepFavorite"), registry.getFavorites());
      } finally {
         ClientContext.moduleRegistry = previousRegistry;
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   private static ModuleQuickAccessState stateOf(ModulePreferencesRegistry registry) throws Exception {
      Field field = ModulePreferencesRegistry.class.getDeclaredField("state");
      field.setAccessible(true);
      return (ModuleQuickAccessState)field.get(registry);
   }

   @Test
   void duplicateRecentsCannotConsumeTheUniqueEntryBudget() {
      JsonArray entries = new JsonArray();
      for (int i = 0; i < 50; i++) entries.add("Newest");
      entries.add("Older");
      entries.add("Oldest");
      assertEquals(java.util.List.of("Newest", "Older", "Oldest"),
         ModulePreferencesRegistry.loadKnownNames(entries, 3,
            java.util.Set.of("Newest", "Older", "Oldest")));
   }

   @Test
   void persistedNewestFirstOrderKeepsFirstOccurrence() {
      JsonArray entries = new JsonArray();
      entries.add("Newest");
      entries.add("Older");
      entries.add("Newest");
      entries.add("Oldest");
      var names = ModulePreferencesRegistry.loadKnownNames(entries, 3,
         java.util.Set.of("Newest", "Older", "Oldest"));
      var state = new ModuleQuickAccessState();
      state.replace(java.util.List.of(), names);
      assertEquals(java.util.List.of("Newest", "Older", "Oldest"), state.getRecentlyUsed());
      assertThrows(UnsupportedOperationException.class, () -> names.clear());
   }

   @Test
   void unknownAndMalformedEntriesDoNotConsumeCapacity() {
      JsonArray entries = new JsonArray();
      entries.add("Unknown");
      entries.add(42);
      entries.add(com.google.gson.JsonNull.INSTANCE);
      entries.add("Bad\u0001Name");
      entries.add("  Known  ");
      entries.add("Other");
      entries.add("Third");
      assertEquals(java.util.List.of("Known", "Other"),
         ModulePreferencesRegistry.loadKnownNames(entries, 2,
            java.util.Set.of("Known", "Other", "Third", "Bad\u0001Name")));
      assertEquals(java.util.List.of(),
         ModulePreferencesRegistry.loadKnownNames(entries, 0, java.util.Set.of("Known")));
   }
}
