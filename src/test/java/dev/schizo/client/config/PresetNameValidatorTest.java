package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PresetNameValidatorTest {
   @TempDir Path temporaryDirectory;

   @Test
   void normalizesJsonExtensionAndResolvesInsideCategory() {
      assertEquals("combat", PresetNameValidator.normalize("combat.JSON"));
      Path category = temporaryDirectory.resolve("presets/modules");
      assertEquals(category.toAbsolutePath().normalize().resolve("combat.json"),
         PresetNameValidator.resolve(category, "combat"));
   }

   @Test
   void rejectsTraversalPathsAndPlatformReservedNames() {
      for (String name : new String[] {"", ".", "..", "../outside", "foo..bar", "a/b", "a\\b",
         "C:outside", "CON", "nul.txt", "trailing.", "bad:name", "name?"}) {
         assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.normalize(name), name);
      }
   }

   @Test
   void rejectsWindowsSuperscriptDeviceNamesOnEveryPlatform() {
      for (String name : new String[] {"COM¹", "com².JSON", "Com³.backup", "LPT¹", "lpt².json", "LpT³.profile"}) {
         assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.normalize(name), name);
         assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.resolve(temporaryDirectory, name), name);
      }
      for (String name : new String[] {"COM⁴", "LPT⁴", "測定²", "COM¹ notes", "my.LPT²"}) {
         assertEquals(name, PresetNameValidator.normalize(name));
         assertEquals(temporaryDirectory.toAbsolutePath().normalize().resolve(name + ".json"),
            PresetNameValidator.resolve(temporaryDirectory, name));
      }
   }

   @Test
   void rejectsOverlongNames() {
      assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.normalize("x".repeat(65)));
   }
   @Test
   void canonicalNamesAreIdempotentAndRepeatedExtensionsAreRejected() {
      for (String input : new String[] {"Gameplay", "Gameplay.JSON", "ui.dark.json", "測定.json"}) {
         String canonical = PresetNameValidator.normalize(input);
         assertEquals(canonical, PresetNameValidator.normalize(canonical));
      }
      for (String input : new String[] {"Gameplay.json.json", "Gameplay.JSON.JsOn", "Gameplay.json.json.json"}) {
         assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.normalize(input));
         assertThrows(IllegalArgumentException.class, () -> PresetNameValidator.resolve(temporaryDirectory, input));
      }
   }
}
