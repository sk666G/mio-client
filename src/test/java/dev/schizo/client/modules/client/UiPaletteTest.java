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
   void schizoPaletteUsesPureRedAndNeutralBlack() {
      UiPalette palette = UIModule.PaletteChoice.SCHIZO.getPalette();

      assertEquals(Color.RED, palette.accent());
      assertEquals(new Color(15, 15, 15, 250), palette.background());
      assertEquals(new Color(28, 28, 28, 240), palette.button());
   }
}
