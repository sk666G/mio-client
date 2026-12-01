package dev.schizo.client.modules.client;

import java.awt.Color;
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

   private UiPaletteMigration() {}

   static Action resolve(PaletteChoice choice, UiPalette actual) {
      if (choice == PaletteChoice.CUSTOM) return Action.KEEP;
      if (choice == PaletteChoice.MIO && FORMER_RED_MIO.equals(actual)) return Action.MIGRATE_LEGACY;
      if (choice == PaletteChoice.SCHIZO && (LEGACY_SCHIZO.equals(actual) || FORMER_CRIMSON.equals(actual)
         || FORMER_RED_SCHIZO.equals(actual))) return Action.MIGRATE_LEGACY;
      return actual.equals(choice.getPalette()) ? Action.KEEP : Action.PRESERVE_CUSTOM;
   }
}
