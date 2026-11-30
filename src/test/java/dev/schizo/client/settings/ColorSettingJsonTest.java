package dev.schizo.client.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.Color;
import org.junit.jupiter.api.Test;

class ColorSettingJsonTest {
   @Test
   void rejectsInvalidModeBeforeChangingColor() {
      Color original = new Color(10, 20, 30, 40);
      ColorSetting setting = new ColorSetting("Color", original);
      JsonArray rgba = new JsonArray();
      for (int channel : new int[] {100, 110, 120, 130}) rgba.add(channel);
      JsonObject input = new JsonObject();
      input.add("rgba", rgba);
      input.addProperty("rainbow", false);
      input.addProperty("sync", "invalid");

      assertThrows(IllegalArgumentException.class, () -> setting.fromJson(input));
      assertEquals(original, setting.getValue());
      assertFalse(setting.isSynced());
      input.addProperty("rainbow", true);
      input.add("sync", new JsonArray());
      assertThrows(IllegalArgumentException.class, () -> setting.fromJson(input));
      assertEquals(original, setting.getValue());
   }

   @Test
   void acceptsLegacyBooleanStringsAndArrayColors() {
      ColorSetting setting = new ColorSetting("Color", Color.BLACK);
      JsonArray rgba = new JsonArray();
      for (int channel : new int[] {1, 2, 3, 4}) rgba.add(channel);
      JsonObject input = new JsonObject();
      input.add("rgba", rgba);
      input.addProperty("rainbow", "false");
      input.addProperty("sync", "FALSE");
      setting.fromJson(input);
      assertEquals(new Color(1, 2, 3, 4), setting.getValue());
      setting.fromJson(rgba);
      assertEquals(new Color(1, 2, 3, 4), setting.getValue());
   }
}
