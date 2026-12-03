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

   @Test void unshortenableShortcutIsMeasuredOnlyOnce() {
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      assertEquals("", ModuleRowText.fitStatus("[F12]", 4, text -> {
         calls.incrementAndGet();
         return text.length();
      }));
      assertEquals(1, calls.get());
   }

   @Test void shortcutLabelsStayWholeOrUseUnambiguousAbbreviations() {
      java.util.function.ToDoubleFunction<String> width = String::length;
      assertEquals("[RIGHT_SHIFT]", ModuleRowText.fitStatus("[RIGHT_SHIFT]", 13, width));
      assertEquals("[RSHIFT]", ModuleRowText.fitStatus("[RIGHT_SHIFT]", 8, width));
      assertEquals("", ModuleRowText.fitStatus("[RIGHT_SHIFT]", 7, width));
      assertEquals("beta [LCTRL]", ModuleRowText.fitStatus("beta [LEFT_CONTROL]", 12, width));
      assertEquals("[F4]", ModuleRowText.fitStatus("[F4]", 4, width));
      assertEquals("", ModuleRowText.fitStatus("[F4]", 3, width));
      assertEquals("", ModuleRowText.fitStatus("[A]", Float.NaN, width));
      assertEquals("", ModuleRowText.fitStatus("[A]", 20, v -> Double.NaN));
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
   @Test void expansionIndicatorIsCenteredInTheReservedSlot() {
      for (int width = 32; width <= 256; width++) {
         float right = 17 + width;
         float center = ModuleRowText.indicatorCenterX(right);
         float labelEnd = 17 + ModuleRowText.nameInset(true)
            + ModuleRowText.labelWidth(width, false, true, true);
         assertEquals(right - 9F, center);
         assertTrue(center - 3F > labelEnd);
         assertTrue(center + 3F < right - 4F);
      }
   }

   @Test void floatingRowsOwnOnlyTheirVisibleHalfOpenBounds() {
      assertTrue(ModuleRowText.visibleRowHit(10, 25, 10, 92, 20, 16, 25, 48));
      assertFalse(ModuleRowText.visibleRowHit(10, 24.99, 10, 92, 20, 16, 25, 48));
      assertFalse(ModuleRowText.visibleRowHit(10, 36, 10, 92, 20, 16, 25, 48));
      assertTrue(ModuleRowText.visibleRowHit(10, 36, 10, 92, 36, 16, 25, 48));
      assertTrue(ModuleRowText.visibleRowHit(101.99, 47.99, 10, 92, 36, 16, 25, 48));
      assertFalse(ModuleRowText.visibleRowHit(102, 47, 10, 92, 36, 16, 25, 48));
      assertFalse(ModuleRowText.visibleRowHit(10, 48, 10, 92, 36, 16, 25, 48));
      assertFalse(ModuleRowText.visibleRowHit(10, 25, 10, 92, 20, 16, 25, 25));
      assertFalse(ModuleRowText.visibleRowHit(Double.NaN, 25, 10, 92, 20, 16, 25, 48));
   }
}
