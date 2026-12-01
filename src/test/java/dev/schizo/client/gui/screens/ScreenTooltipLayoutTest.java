package dev.schizo.client.gui.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScreenTooltipLayoutTest {
   @Test
   void keepsTooltipPositionWhenItAlreadyFits() {
      assertEquals(40.0F, ScreenTooltipLayout.clampStart(40.0F, 80.0F, 200.0F), 0.0001F);
   }

   @Test
   void clampsTooltipAgainstBothViewportEdges() {
      assertEquals(0.0F, ScreenTooltipLayout.clampStart(-12.0F, 80.0F, 200.0F), 0.0001F);
      assertEquals(120.0F, ScreenTooltipLayout.clampStart(180.0F, 80.0F, 200.0F), 0.0001F);
   }

   @Test
   void anchorsOversizedTooltipAtViewportOrigin() {
      assertEquals(0.0F, ScreenTooltipLayout.clampStart(50.0F, 240.0F, 200.0F), 0.0001F);
   }

   @Test
   void preservesPositionForInvalidGeometry() {
      assertEquals(25.0F, ScreenTooltipLayout.clampStart(25.0F, 0.0F, 200.0F), 0.0001F);
      assertEquals(25.0F, ScreenTooltipLayout.clampStart(25.0F, 80.0F, 0.0F), 0.0001F);
   }

   @Test
   void tooltipPlacementUsesActualPointerWhenAnimationLags() {
      assertEquals(62F, ScreenTooltipLayout.pointerStart(50F, 10F, 80F, 200F, 12F, 8F));
      assertEquals(0F, ScreenTooltipLayout.pointerStart(170F, 10F, 80F, 200F, 12F, 8F));
      assertEquals(82F, ScreenTooltipLayout.pointerStart(170F, 190F, 80F, 200F, 12F, 8F));
      assertEquals(120F, ScreenTooltipLayout.pointerStart(40F, 190F, 80F, 200F, 12F, 8F));
      assertEquals(62F, ScreenTooltipLayout.pointerStart(50F, Float.NaN, 80F, 200F, 12F, 8F));
   }

   @Test
   void tooltipPlacementUsesLargerSideWhenNeitherSideFits() {
      assertEquals(30F, ScreenTooltipLayout.pointerStart(20F, 20F, 170F, 200F, 12F, 8F));
      assertEquals(0F, ScreenTooltipLayout.pointerStart(180F, 180F, 240F, 200F, 12F, 8F));
      assertEquals(0F, ScreenTooltipLayout.pointerStart(50F, 50F, 80F, 0F, 12F, 8F));
      for (int pointer = 0; pointer <= 200; pointer++) {
         for (int smooth : new int[]{0, 100, 200}) {
            float left = ScreenTooltipLayout.pointerStart(pointer, smooth, 80F, 200F, 12F, 8F);
            org.junit.jupiter.api.Assertions.assertTrue(left >= 0F && left + 80F <= 200F);
            if (200F - pointer - 12F >= 80F) org.junit.jupiter.api.Assertions.assertTrue(left >= pointer + 12F);
            else if (pointer - 8F >= 80F) org.junit.jupiter.api.Assertions.assertTrue(left + 80F <= pointer - 8F);
         }
      }
   }

   @Test
   void wrapsWordsAndPreservesExplicitParagraphs() {
      var layout=ScreenTooltipLayout.wrap("alpha beta\n\ngamma",5,8,String::length);
      assertEquals(java.util.List.of("alpha","beta","","gamma"),layout.lines());
      assertEquals(5F,layout.width());
   }

   @Test
   void retainsCompleteWordsAtExactWidthBeforeWhitespace() {
      var layout = ScreenTooltipLayout.wrap("ab cd ef gh", 5, 2, String::length);
      assertEquals(java.util.List.of("ab cd", "ef gh"), layout.lines());
      assertEquals(5F, layout.width());
      var unicode = ScreenTooltipLayout.wrap("😀 ab cd", 5, 2, String::length);
      assertEquals(java.util.List.of("😀 ab", "cd"), unicode.lines());
   }

   @Test
   void truncatesToViewportAndDoesNotSplitSurrogatePairs() {
      var layout=ScreenTooltipLayout.wrap("😀😀😀😀",2,2,String::length);
      assertEquals(java.util.List.of("😀","…"),layout.lines());
      assertEquals(2F,layout.width());
      var tiny=ScreenTooltipLayout.wrap("hello",0,2,String::length);
      assertEquals(java.util.List.of(),tiny.lines());
   }

   @Test
   void invalidFontMeasurementsCannotPublishInvalidTooltipGeometry() {
      for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -1D}) {
         var layout = ScreenTooltipLayout.wrap("hello world", 20, 2, ignored -> invalid);
         assertEquals(java.util.List.of(), layout.lines());
         assertEquals(0F, layout.width());
      }
      var calls = new java.util.concurrent.atomic.AtomicInteger();
      var changed = ScreenTooltipLayout.wrap("hello", 20, 2,
         text -> calls.getAndIncrement() == 0 ? 5D : Double.NaN);
      assertEquals(java.util.List.of(), changed.lines());
      assertEquals(0F, changed.width());
   }

   @Test
   void validEllipsisCanRecoverFromAnUnmeasurableLabel() {
      var layout = ScreenTooltipLayout.wrap("hello", 5, 2,
         text -> text.equals("…") ? 1D : Double.NaN);
      assertEquals(java.util.List.of("…"), layout.lines());
      assertEquals(1F, layout.width());
   }

   @Test
   void longUnbrokenWordsAndLargeInputsAreBounded() {
      var layout=ScreenTooltipLayout.wrap("a".repeat(10000),10,100,String::length);
      assertEquals(24,layout.lines().size());
      org.junit.jupiter.api.Assertions.assertTrue(layout.lines().getLast().endsWith("…"));
      org.junit.jupiter.api.Assertions.assertTrue(layout.lines().stream().allMatch(line->line.length()<=10));
   }
}
