package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.config.ConfigurationSaveGate;
import dev.schizo.client.settings.options.PresetCategory;
import org.junit.jupiter.api.Test;

class ContextProfileRegistryConfigTest {
   @Test
   void diskValidationAcceptsTheCurrentSerializedDocument() {
      ContextProfileRegistry registry = new ContextProfileRegistry();
      try {
         registry.addRule("example.org", "any", "survival", PresetCategory.HUD, "layout");

         assertDoesNotThrow(() -> registry.validateForLoad(registry.toJson()));
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void diskValidationRejectsMalformedRulesAndProtectsExistingState() throws Exception {
      ContextProfileRegistry registry = new ContextProfileRegistry();
      try {
         registry.addRule("keep.example", "any", "any", PresetCategory.HUD, "keep");
         JsonObject before = registry.toJson().getAsJsonObject().deepCopy();

         JsonObject malformed = new JsonObject();
         malformed.addProperty("version", ContextProfileRegistry.CURRENT_SCHEMA_VERSION);
         JsonArray profiles = new JsonArray();
         profiles.add(new JsonObject());
         malformed.add("profiles", profiles);

         ConfigurationSaveGate gate = new ConfigurationSaveGate();
         assertThrows(IllegalArgumentException.class,
            () -> gate.loadAndProtectOnFailure(registry.getConfigName(), () -> registry.validateForLoad(malformed)));

         assertTrue(gate.isSaveSuspended(registry.getConfigName()));
         assertFalse(gate.isSaveSuspended("other.json"));
         assertEquals(before, registry.toJson());
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void diskValidationRejectsFractionalVersionsAndOversizedRuleLists() {
      ContextProfileRegistry registry = new ContextProfileRegistry();
      try {
         JsonObject fractional = JsonParser.parseString("""
            {"version":1.0000000000000001,"profiles":[]}
            """).getAsJsonObject();
         assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(fractional));

         JsonObject oversized = new JsonObject();
         oversized.addProperty("version", ContextProfileRegistry.CURRENT_SCHEMA_VERSION);
         JsonArray profiles = new JsonArray();
         for (int index = 0; index <= ContextProfileRegistry.MAX_RULES; index++) {
            profiles.add(new JsonObject());
         }
         oversized.add("profiles", profiles);
         assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(oversized));
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }

   @Test
   void directApplicationRetainsItsBestEffortMalformedRuleBehavior() {
      ContextProfileRegistry registry = new ContextProfileRegistry();
      try {
         registry.addRule("keep.example", "any", "any", PresetCategory.HUD, "keep");
         JsonObject document = new JsonObject();
         document.addProperty("version", ContextProfileRegistry.CURRENT_SCHEMA_VERSION);
         JsonArray profiles = new JsonArray();
         profiles.add(new JsonObject());
         document.add("profiles", profiles);

         assertDoesNotThrow(() -> registry.fromJson(document));
         assertTrue(registry.getRules().isEmpty());
      } finally {
         ClientAccess.eventBus.unsubscribe(registry);
      }
   }
}
