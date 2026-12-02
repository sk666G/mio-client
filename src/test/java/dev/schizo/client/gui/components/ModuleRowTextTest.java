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

   @Test void floatingRowsRemoveFavoriteSlotAndRecoverLabelWidth() {
      assertFalse(ModuleRowText.showFavoriteControl(false, true));
      assertFalse(ModuleRowText.showFavoriteControl(false, false));
      assertTrue(ModuleRowText.showFavoriteControl(true, true));
      assertFalse(ModuleRowText.showFavoriteControl(true, false));
      assertEquals(5F, ModuleRowText.nameInset(true));
      assertEquals(81F, ModuleRowText.labelWidth(100, false, true, true));
      assertEquals(91F, ModuleRowText.labelWidth(100, false, false, true));
      assertEquals(0F, ModuleRowText.labelWidth(5, false, true, true));
      assertEquals(16F, ModuleRowText.labelWidth(100, false, true, true)
         - ModuleRowText.labelWidth(100, true, true));
   }

   @Test void onlyReduceTypographyWhenItRecoversTheEntireName() {
      assertEquals(1F, ModuleRowText.nameScale(65F, 65F));
      assertEquals(0.95F, ModuleRowText.nameScale(68F, 65F));
      assertEquals(0.9F, ModuleRowText.nameScale(70F, 65F));
      assertEquals(1F, ModuleRowText.nameScale(80F, 65F));
      assertEquals(1F, ModuleRowText.nameScale(Float.NaN, 65F));
      assertEquals(1F, ModuleRowText.nameScale(70F, 0F));
      assertEquals(1F, ModuleRowText.nameScale(70F, Float.POSITIVE_INFINITY));
      for (int available = 1; available <= 200; available++) {
         for (int measured = 1; measured <= 240; measured++) {
            float scale = ModuleRowText.nameScale(measured, available);
            if (scale < 1F) {
               assertTrue(measured > available);
               assertTrue(measured * scale <= available);
               assertTrue(scale == 0.95F || scale == 0.9F);
               if (scale == 0.9F) assertTrue(measured * 0.95F > available);
            } else {
               assertTrue(measured <= available || measured * 0.9F > available);
            }
         }
      }
   }

   @Test void fitsLabelsWithoutSplittingSupplementaryCharacters() {
      java.util.function.ToDoubleFunction<String> width = s -> s.codePointCount(0, s.length());
      assertEquals("HUD", ModuleRowText.fit("HUD", 3, width));
      assertEquals("A😀...", ModuleRowText.fit("A😀BCDEF", 5, width));
      assertEquals("", ModuleRowText.fit("abcdef", 2, width));
      assertEquals("...", ModuleRowText.fit("abcdef", 3, width));
   }
}
