package dev.schizo.client.modules.client;

import java.awt.Color;
import dev.schizo.client.modules.client.UIModule.PaletteChoice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UiPaletteMigrationTest {
   private static com.google.gson.JsonObject stock(PaletteChoice choice) {
      var module = new com.google.gson.JsonObject();
      var settings = new com.google.gson.JsonObject();
      module.add("settings", settings);
      module.addProperty("key", 344);
      settings.addProperty("Palette", choice.getName());
      var p = choice.getPalette();
      var colors = new java.awt.Color[]{p.accent(), p.background(), p.button(), p.enabled(), p.tint(), p.gradient(),
         UIModule.MIO_TEXT, UIModule.MIO_ENABLED_TEXT};
      var keys = new String[]{"Color","BgColor","BgButton","BgEnabled","Tint","GradientColor","TextColor","EnabledColor"};
      var codec = new dev.schizo.client.config.ColorJsonConverter();
      for (int i = 0; i < keys.length; i++) {
         var c = new com.google.gson.JsonObject();
         c.add("rgba", codec.toJson(colors[i]));
         c.addProperty("rainbow", false);
         c.addProperty("sync", false);
         settings.add(keys[i], c);
      }
      return module;
   }

   @Test void upgradesStockPurpleOnceWithoutChangingOtherPreferences() {
      assertEquals(PaletteChoice.ZIO_RED, UIModule.DEFAULT_PALETTE);
      for (var old : new PaletteChoice[]{PaletteChoice.MIO, PaletteChoice.SCHIZO}) {
         var input = stock(old);
         var copy = input.deepCopy();
         var migrated = UiPaletteMigration.adoptRedDefault(input).getAsJsonObject();
         assertEquals(copy, input);
         assertEquals(344, migrated.get("key").getAsInt());
         var settings = migrated.getAsJsonObject("settings");
         assertEquals("Zio Red", settings.get("Palette").getAsString());
         var codec = new dev.schizo.client.config.ColorJsonConverter();
         assertEquals(PaletteChoice.ZIO_RED.getPalette().accent(), codec.fromJson(settings.getAsJsonObject("Color").get("rgba")));
         assertEquals(UIModule.ZIO_RED_TEXT, codec.fromJson(settings.getAsJsonObject("TextColor").get("rgba")));
         assertSame(migrated, UiPaletteMigration.adoptRedDefault(migrated));
      }
      var unmarked = stock(PaletteChoice.MIO);
      unmarked.getAsJsonObject("settings").remove("Palette");
      assertEquals("Zio Red", UiPaletteMigration.adoptRedDefault(unmarked).getAsJsonObject()
         .getAsJsonObject("settings").get("Palette").getAsString());
   }

   @Test void preservesCustomDynamicPartialAndDeliberatelySelectedPurple() {
      var modern = stock(PaletteChoice.MIO);
      modern.addProperty(UiPaletteMigration.REVISION_KEY, 1);
      assertSame(modern, UiPaletteMigration.adoptRedDefault(modern));
      var custom = stock(PaletteChoice.MIO);
      custom.getAsJsonObject("settings").addProperty("Palette", "Custom");
      assertSame(custom, UiPaletteMigration.adoptRedDefault(custom));
      var dynamic = stock(PaletteChoice.MIO);
      dynamic.getAsJsonObject("settings").getAsJsonObject("TextColor").addProperty("sync", true);
      assertSame(dynamic, UiPaletteMigration.adoptRedDefault(dynamic));
      var partial = stock(PaletteChoice.MIO);
      partial.getAsJsonObject("settings").remove("BgColor");
      assertSame(partial, UiPaletteMigration.adoptRedDefault(partial));
      var changed = stock(PaletteChoice.MIO);
      changed.getAsJsonObject("settings").getAsJsonObject("TextColor").add("rgba",
         new dev.schizo.client.config.ColorJsonConverter().toJson(Color.GREEN));
      assertSame(changed, UiPaletteMigration.adoptRedDefault(changed));
   }

   @Test void migratesOnlyCompleteLegacyNamedPalette() {
      var old = UiPaletteMigration.LEGACY_SCHIZO;
      assertEquals(UiPaletteMigration.Action.MIGRATE_LEGACY, UiPaletteMigration.resolve(PaletteChoice.SCHIZO, old));
      var customized = new UiPalette(old.accent(), Color.BLACK, old.button(), old.enabled(), old.tint(), old.gradient());
      assertEquals(UiPaletteMigration.Action.PRESERVE_CUSTOM, UiPaletteMigration.resolve(PaletteChoice.SCHIZO, customized));
      assertEquals(UiPaletteMigration.Action.KEEP, UiPaletteMigration.resolve(PaletteChoice.CUSTOM, old));
   }

   @Test void migratesFormerCrimsonOnlyWhenNamedAndUnmodified() {
      var old = UiPaletteMigration.FORMER_CRIMSON;
      assertEquals(UiPaletteMigration.Action.MIGRATE_LEGACY, UiPaletteMigration.resolve(PaletteChoice.SCHIZO, old));
      assertEquals(UiPaletteMigration.Action.KEEP, UiPaletteMigration.resolve(PaletteChoice.CUSTOM, old));
      assertEquals(UiPaletteMigration.Action.PRESERVE_CUSTOM, UiPaletteMigration.resolve(PaletteChoice.SCHIZO,
         new UiPalette(old.accent(), Color.BLACK, old.button(), old.enabled(), old.tint(), old.gradient())));
   }

   @Test void migratesExactRedPresetsButPreservesCustomColors() {
      assertEquals(UiPaletteMigration.Action.MIGRATE_LEGACY,
         UiPaletteMigration.resolve(PaletteChoice.MIO, UiPaletteMigration.FORMER_RED_MIO));
      assertEquals(UiPaletteMigration.Action.MIGRATE_LEGACY,
         UiPaletteMigration.resolve(PaletteChoice.SCHIZO, UiPaletteMigration.FORMER_RED_SCHIZO));
      assertEquals(UiPaletteMigration.Action.KEEP,
         UiPaletteMigration.resolve(PaletteChoice.CUSTOM, UiPaletteMigration.FORMER_RED_MIO));
      var old = UiPaletteMigration.FORMER_RED_MIO;
      assertEquals(UiPaletteMigration.Action.PRESERVE_CUSTOM,
         UiPaletteMigration.resolve(PaletteChoice.MIO,
            new UiPalette(Color.BLUE, old.background(), old.button(), old.enabled(), old.tint(), old.gradient())));
   }

   @Test void keepsNamedPalettesAndPreservesMismatchedColors() {
      for (var choice : PaletteChoice.values()) {
         if (choice == PaletteChoice.CUSTOM) continue;
         assertEquals(UiPaletteMigration.Action.KEEP, UiPaletteMigration.resolve(choice, choice.getPalette()));
      }
      assertEquals(UiPaletteMigration.Action.PRESERVE_CUSTOM,
         UiPaletteMigration.resolve(PaletteChoice.MIDNIGHT, PaletteChoice.FROST.getPalette()));
   }
}
