package dev.schizo.client.modules.client;

import java.awt.Color;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.schizo.client.config.ColorJsonConverter;
import dev.schizo.client.modules.client.UIModule.PaletteChoice;

/** Preserve custom colors; migrate only exact prior named palettes. */
final class UiPaletteMigration {
   enum Action { KEEP, MIGRATE_LEGACY, PRESERVE_CUSTOM }

   static final UiPalette LEGACY_SCHIZO = new UiPalette(
      new Color(190, 255, 64, 220),
      new Color(18, 22, 26, 230),
      new Color(32, 38, 42, 205),
      new Color(190, 255, 64, 120),
      new Color(8, 12, 15, 150),
      new Color(105, 160, 35, 24)
   );

   static final UiPalette FORMER_CRIMSON = new UiPalette(
      new Color(231, 57, 77, 235),
      new Color(19, 20, 26, 250),
      new Color(33, 34, 42, 220),
      new Color(161, 34, 51, 150),
      new Color(8, 9, 13, 195),
      new Color(111, 19, 36, 18)
   );

   static final UiPalette FORMER_RED_MIO = new UiPalette(
         new Color(138, 0, 0, 130),
         new Color(12, 12, 12, 180),
         new Color(255, 0, 0, 255),
         new Color(93, 0, 0, 90),
         new Color(0, 0, 0, 122),
         new Color(128, 0, 0, 87)
   );

   static final UiPalette FORMER_RED_SCHIZO = new UiPalette(
         new Color(255, 0, 0, 255),
         new Color(18, 18, 20, 240),
         new Color(29, 29, 32, 235),
         new Color(175, 0, 0, 150),
         new Color(8, 8, 10, 125),
         new Color(130, 0, 0, 24)
   );

   static final String REVISION_KEY = "uiPaletteRevision";
   private static final ColorJsonConverter COLOR_CODEC = new ColorJsonConverter();
   private static final String[] COLOR_KEYS = {
      "Color", "BgColor", "BgButton", "BgEnabled", "Tint", "GradientColor", "TextColor", "EnabledColor"
   };

   private UiPaletteMigration() {}

   /** Upgrade only complete, fixed, unmodified stock purple palettes. A saved revision
    * distinguishes deliberate future purple choices from the former shipped defaults. */
   static JsonElement adoptRedDefault(JsonElement input) {
      if (!(input instanceof JsonObject module) || module.has(REVISION_KEY)
         || !(module.get("settings") instanceof JsonObject settings)) return input;
      JsonElement marker = settings.get("Palette");
      boolean mio = marker == null || new JsonPrimitive("Mio").equals(marker);
      boolean schizo = marker == null || new JsonPrimitive("Schizo").equals(marker);
      if (!(mio && matches(settings, PaletteChoice.MIO.getPalette(), UIModule.MIO_TEXT, UIModule.MIO_ENABLED_TEXT))
         && !(schizo && matches(settings, PaletteChoice.SCHIZO.getPalette(), UIModule.MIO_TEXT, UIModule.MIO_ENABLED_TEXT))) return input;
      JsonObject result = module.deepCopy();
      JsonObject next = result.getAsJsonObject("settings");
      next.addProperty("Palette", PaletteChoice.ZIO_RED.getName());
      Color[] colors = colors(PaletteChoice.ZIO_RED.getPalette(), UIModule.ZIO_RED_TEXT, UIModule.ZIO_RED_ENABLED_TEXT);
      for (int i = 0; i < COLOR_KEYS.length; i++) {
         JsonObject fixed = new JsonObject();
         fixed.add("rgba", COLOR_CODEC.toJson(colors[i]));
         fixed.addProperty("rainbow", false);
         fixed.addProperty("sync", false);
         next.add(COLOR_KEYS[i], fixed);
      }
      result.addProperty(REVISION_KEY, 1);
      return result;
   }

   private static Color[] colors(UiPalette palette, Color text, Color enabledText) {
      return new Color[]{palette.accent(), palette.background(), palette.button(), palette.enabled(),
         palette.tint(), palette.gradient(), text, enabledText};
   }

   private static boolean matches(JsonObject settings, UiPalette palette, Color text, Color enabledText) {
      Color[] expected = colors(palette, text, enabledText);
      for (int i = 0; i < COLOR_KEYS.length; i++) {
         JsonElement value = settings.get(COLOR_KEYS[i]);
         if (value instanceof JsonObject color) {
            if (!new JsonPrimitive(false).equals(color.get("rainbow"))
               || !new JsonPrimitive(false).equals(color.get("sync"))) return false;
            value = color.get("rgba");
         }
         if (!COLOR_CODEC.toJson(expected[i]).equals(value)) return false;
      }
      return true;
   }

   static Action resolve(PaletteChoice choice, UiPalette actual) {
      if (choice == PaletteChoice.CUSTOM) return Action.KEEP;
      if (choice == PaletteChoice.MIO && FORMER_RED_MIO.equals(actual)) return Action.MIGRATE_LEGACY;
      if (choice == PaletteChoice.SCHIZO && (LEGACY_SCHIZO.equals(actual) || FORMER_CRIMSON.equals(actual)
         || FORMER_RED_SCHIZO.equals(actual))) return Action.MIGRATE_LEGACY;
      return actual.equals(choice.getPalette()) ? Action.KEEP : Action.PRESERVE_CUSTOM;
   }
}
