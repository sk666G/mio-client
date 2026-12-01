package dev.schizo.client.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.schizo.client.settings.NamedEntry;
import dev.schizo.client.utils.collections.NamedIdentifier;
import java.awt.Color;
import org.junit.jupiter.api.Test;

class SettingDiskValidationTest {
   @Test
   void stringSettingsRejectNonStringDiskValuesWithoutChangingLiveState() {
      StringSetting setting = new StringSetting("Text", "original");
      assertDoesNotThrow(() -> setting.validateForLoad(setting.toJson()));
      for (String invalid : new String[]{"true", "42", "null", "{}", "[]"}) {
         assertThrows(IllegalArgumentException.class,
            () -> setting.validateForLoad(JsonParser.parseString(invalid)));
      }
      assertThrows(IllegalArgumentException.class, () -> setting.validateForLoad(null));
      assertEquals("original", setting.getValue());
   }

   @Test
   void booleanSettingsRejectStringCoercion() {
      BooleanSetting setting = new BooleanSetting("Enabled", true);

      assertDoesNotThrow(() -> setting.validateForLoad(JsonParser.parseString("true")));
      assertThrows(IllegalArgumentException.class,
         () -> setting.validateForLoad(JsonParser.parseString("\"false\"")));
   }

   @Test
   void colorSettingsValidateLegacyArraysAndCompleteObjectsWithoutMutation() {
      ColorSetting setting = new ColorSetting("Color", Color.RED);
      JsonArray legacy = JsonParser.parseString("[1,2,3,4]").getAsJsonArray();
      assertDoesNotThrow(() -> setting.validateForLoad(legacy));

      JsonObject incomplete = new JsonObject();
      incomplete.add("rgba", legacy);
      incomplete.addProperty("rainbow", false);
      assertThrows(IllegalArgumentException.class, () -> setting.validateForLoad(incomplete));
      assertEquals(Color.RED, setting.getValue());
   }

   @Test
   void enumSettingsRejectUnknownValuesInsteadOfFallingBackToTheFirstChoice() {
      EnumSetting<TestChoice> setting = new EnumSetting<>("Choice", TestChoice.FIRST);

      assertDoesNotThrow(() -> setting.validateForLoad(JsonParser.parseString("\"second\"")));
      assertThrows(IllegalArgumentException.class,
         () -> setting.validateForLoad(JsonParser.parseString("\"unknown\"")));
   }

   @Test
   void identifierSettingsRejectMissingPropertiesBeforeNoOpApplication() {
      IdentifierSetting setting = new IdentifierSetting("Sound", new NamedIdentifier("system", "default"));
      JsonObject incomplete = new JsonObject();
      incomplete.addProperty("name", "bell");

      assertThrows(IllegalArgumentException.class, () -> setting.validateForLoad(incomplete));

      JsonObject valid = new JsonObject();
      valid.addProperty("name", "bell");
      valid.addProperty("category", "system");
      assertDoesNotThrow(() -> setting.validateForLoad(valid));
   }

   @Test
   void integerSettingsRejectFractionalAndOverflowingValues() {
      NumberSetting<Integer> setting = new NumberSetting<>("Count", 1, 0, 100);

      assertDoesNotThrow(() -> setting.validateForLoad(JsonParser.parseString("42")));
      assertThrows(IllegalArgumentException.class,
         () -> setting.validateForLoad(JsonParser.parseString("1.5")));
      assertThrows(IllegalArgumentException.class,
         () -> setting.validateForLoad(JsonParser.parseString("2147483648")));
   }

   @Test
   void stringSetsRejectNonArraysAndNonPrimitiveEntries() {
      StringSetSetting setting = new StringSetSetting("Names", "default");
      assertThrows(IllegalArgumentException.class,
         () -> setting.validateForLoad(JsonParser.parseString("\"not-an-array\"")));

      JsonArray malformed = new JsonArray();
      malformed.add(new JsonObject());
      assertThrows(IllegalArgumentException.class, () -> setting.validateForLoad(malformed));

      JsonArray valid = new JsonArray();
      valid.add("name");
      valid.add(7);
      assertDoesNotThrow(() -> setting.validateForLoad(valid));
   }

   private enum TestChoice implements NamedEntry {
      FIRST("first"),
      SECOND("second");

      private final String name;

      TestChoice(String name) {
         this.name = name;
      }

      @Override
      public String getName() {
         return this.name;
      }
   }
}
