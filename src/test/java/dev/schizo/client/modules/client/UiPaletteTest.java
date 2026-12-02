package dev.schizo.client.modules.client;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UiPaletteTest {
   @Test
   void namedPalettesProvideCompleteDistinctColorSets() {
      Set<Integer> accents = new HashSet<>();
      for (UIModule.PaletteChoice choice : UIModule.PaletteChoice.values()) {
         if (choice == UIModule.PaletteChoice.CUSTOM) {
            assertNull(choice.getPalette());
            continue;
         }

         UiPalette palette = choice.getPalette();
         assertNotNull(palette);
         assertNotNull(palette.accent());
         assertNotNull(palette.background());
         assertNotNull(palette.button());
         assertNotNull(palette.enabled());
         assertNotNull(palette.tint());
         assertNotNull(palette.gradient());
         assertTrue(accents.add(palette.accent().getRGB()), "Palette accents should be distinct");
      }
   }

   @Test
   void schizoPaletteUsesBlackAndViolet() {
      UiPalette palette = UIModule.PaletteChoice.SCHIZO.getPalette();

      assertEquals(new Color(147, 51, 234, 255), palette.accent());
      assertEquals(new Color(0, 0, 0, 250), palette.background());
      assertEquals(new Color(15, 15, 15, 235), palette.button());
   }
   @Test
   void mioPaletteUsesBlackSurfacesAndReadableVioletAccents() {
      UiPalette palette = UIModule.PaletteChoice.MIO.getPalette();
      assertEquals(new Color(168, 85, 247, 255), palette.accent());
      assertEquals(new Color(0, 0, 0, 235), palette.background());
      assertEquals(new Color(12, 12, 12, 255), palette.button());
      assertEquals(new Color(24, 24, 24, 245), palette.enabled());
      assertEquals(new Color(0, 0, 0, 122), palette.tint());
      assertEquals(new Color(0, 0, 0, 87), palette.gradient());
      assertEquals(new Color(230, 230, 230, 255), UIModule.MIO_TEXT);
      assertEquals(new Color(192, 132, 252, 255), UIModule.MIO_ENABLED_TEXT);
   }

   @Test
   void zioRedPaletteMatchesReferenceConfiguration() {
      UiPalette palette = UIModule.PaletteChoice.ZIO_RED.getPalette();
      assertEquals(new Color(138, 0, 0, 130), palette.accent());
      assertEquals(new Color(12, 12, 12, 180), palette.background());
      assertEquals(new Color(255, 0, 0, 255), palette.button());
      assertEquals(new Color(93, 0, 0, 90), palette.enabled());
      assertEquals(new Color(0, 0, 0, 122), palette.tint());
      assertEquals(new Color(128, 0, 0, 87), palette.gradient());
      assertEquals(new Color(159, 0, 0, 255), UIModule.ZIO_RED_TEXT);
      assertEquals(new Color(126, 0, 0, 255), UIModule.ZIO_RED_ENABLED_TEXT);
      assertEquals(UiPaletteMigration.Action.KEEP,
         UiPaletteMigration.resolve(UIModule.PaletteChoice.ZIO_RED, palette));
   }
}
