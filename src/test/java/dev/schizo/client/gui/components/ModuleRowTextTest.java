package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModuleRowTextTest {
   @Test void labelAndControlsReserveDistinctHorizontalSpace() {
      assertEquals(65.0F, ModuleRowText.labelWidth(100, true, true));
      assertEquals(72.0F, ModuleRowText.favoriteLeft(100, true));
      assertEquals(82.0F, ModuleRowText.favoriteLeft(100, false));
      assertEquals(89.0F, ModuleRowText.labelWidth(100, false, false));
      assertEquals(0.0F, ModuleRowText.labelWidth(5, true, true));
   }

   @Test void fitsLabelsWithoutSplittingSupplementaryCharacters() {
      java.util.function.ToDoubleFunction<String> width = s -> s.codePointCount(0, s.length());
      assertEquals("HUD", ModuleRowText.fit("HUD", 3, width));
      assertEquals("A😀...", ModuleRowText.fit("A😀BCDEF", 5, width));
      assertEquals("", ModuleRowText.fit("abcdef", 2, width));
      assertEquals("...", ModuleRowText.fit("abcdef", 3, width));
   }
}
