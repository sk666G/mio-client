package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.schizo.client.config.ModuleConfigSchema;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModuleRegistrySerializationTest {
   @Test
   void oneModuleSerializationFailureAbortsWholeSnapshot() {
      Module good = new StaticJsonModule("Good");
      Module failing = new FailingJsonModule();

      IllegalStateException failure = assertThrows(
         IllegalStateException.class,
         () -> ModuleRegistry.serializeModules(List.of(good, failing))
      );

      assertTrue(failure.getMessage().contains("Failing"));
      assertInstanceOf(IllegalArgumentException.class, failure.getCause());
   }

   @Test
   void successfulSnapshotContainsMetadataAndModulePayload() {
      JsonObject serialized = ModuleRegistry.serializeModules(List.of(new StaticJsonModule("Good")));

      assertEquals(ModuleConfigSchema.CURRENT_VERSION, serialized.get("version").getAsInt());
      assertEquals("schizo", serialized.get("client").getAsString());
      assertEquals("all", serialized.get("category").getAsString());
      assertTrue(serialized.getAsJsonObject("Good").get("ok").getAsBoolean());
   }

   private static final class StaticJsonModule extends Module {
      private StaticJsonModule(String name) {
         super(name, "serialization test", ModuleCategory.MISC);
      }

      @Override
      public JsonElement toJson() {
         JsonObject json = new JsonObject();
         json.addProperty("ok", true);
         return json;
      }
   }

   private static final class FailingJsonModule extends Module {
      private FailingJsonModule() {
         super("Failing", "serialization failure test", ModuleCategory.MISC);
      }

      @Override
      public JsonElement toJson() {
         throw new IllegalArgumentException("boom");
      }
   }
   @Test
   void diskValidationRejectsNonObjectModulePayloads() {
      JsonObject root = new JsonObject();
      root.add("Good", new JsonObject());

      assertDoesNotThrow(() -> ModuleRegistry.validateConfigEntries(root, List.of(new StaticJsonModule("Good"))));

      root.add("Good", new com.google.gson.JsonArray());
      assertThrows(IllegalArgumentException.class,
         () -> ModuleRegistry.validateConfigEntries(root, List.of(new StaticJsonModule("Good"))));
   }

   @Test
   void diskValidationRejectsNonObjectSettingsContainers() {
      JsonObject module = new JsonObject();
      module.add("settings", new com.google.gson.JsonArray());
      JsonObject root = new JsonObject();
      root.add("Good", module);

      assertThrows(IllegalArgumentException.class,
         () -> ModuleRegistry.validateConfigEntries(root, List.of(new StaticJsonModule("Good"))));
   }

   @Test
   void diskValidationChecksRegistrySetSettingsBeforeTolerantApplicationCanDropEntries() {
      net.minecraft.SharedConstants.tryDetectVersion();
      net.minecraft.server.Bootstrap.bootStrap();
      RegistrySetJsonModule module = new RegistrySetJsonModule();
      JsonObject settings = new JsonObject();
      com.google.gson.JsonArray identifiers = new com.google.gson.JsonArray();
      identifiers.add("not a valid identifier");
      settings.add("Items", identifiers);
      JsonObject moduleDocument = new JsonObject();
      moduleDocument.add("settings", settings);

      assertThrows(IllegalArgumentException.class,
         () -> ModuleRegistry.validateModuleConfigEntry(module, moduleDocument));

      com.google.gson.JsonArray optionalPackIdentifier = new com.google.gson.JsonArray();
      optionalPackIdentifier.add("optional_pack:missing_item");
      settings.add("Items", optionalPackIdentifier);
      assertDoesNotThrow(() -> ModuleRegistry.validateModuleConfigEntry(module, moduleDocument));
   }

   private static final class RegistrySetJsonModule extends Module {
      private RegistrySetJsonModule() {
         super("RegistrySet", "registry-set validation test", ModuleCategory.MISC);
         this.add(new dev.schizo.client.settings.RegistrySetSetting<>(
            "Items", net.minecraft.core.registries.BuiltInRegistries.ITEM
         ));
      }
   }

   @Test
   void diskValidationRejectsCoercedStringSettingBeforeApplyingModuleState() {
      TextJsonModule module = new TextJsonModule();
      JsonObject settings = new JsonObject();
      settings.addProperty("Text", true);
      JsonObject document = new JsonObject();
      document.add("settings", settings);
      var gate = new dev.schizo.client.config.ConfigurationSaveGate();
      assertThrows(IllegalArgumentException.class, () -> gate.loadAndProtectOnFailure("modules.json",
         () -> ModuleRegistry.validateModuleConfigEntry(module, document)));
      assertTrue(gate.isSaveSuspended("modules.json"));
      assertEquals("original", module.text.getValue());
      settings.addProperty("Text", "true");
      assertDoesNotThrow(() -> ModuleRegistry.validateModuleConfigEntry(module, document));
   }

   private static final class TextJsonModule extends Module {
      private final dev.schizo.client.settings.StringSetting text =
         this.add(new dev.schizo.client.settings.StringSetting("Text", "original"));

      private TextJsonModule() {
         super("TextModule", "text validation test", ModuleCategory.MISC);
      }
   }

}
