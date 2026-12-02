package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class EnumDropdownGeometryTest {
   @Test void rowOffsetsFollowCurrentFontHeight() {
      assertEquals(16, EnumDropdownGeometry.offset(0, 16));
      assertEquals(48, EnumDropdownGeometry.offset(2, 16));
      assertEquals(63, EnumDropdownGeometry.offset(2, 21));
   }

   @Test void selectionHighlightUsesCurrentGeometryAndNeverLeavesOptionRows() {
      assertEquals(24F, EnumDropdownGeometry.selectionOffset(1.5F, 4, 16));
      assertEquals(31.5F, EnumDropdownGeometry.selectionOffset(1.5F, 4, 21));
      assertEquals(63F, EnumDropdownGeometry.selectionOffset(4F, 4, 21));
      assertEquals(0F, EnumDropdownGeometry.selectionOffset(-1F, 4, 21));
      assertEquals(0F, EnumDropdownGeometry.selectionOffset(Float.NaN, 4, 21));
      assertEquals(0F, EnumDropdownGeometry.selectionOffset(1F, 0, 21));
      assertEquals(0F, EnumDropdownGeometry.selectionOffset(1F, 4, 0));
      assertEquals(0F, EnumDropdownGeometry.selectionOffset(2F, 1, 21));
   }

   @Test void clippedRowsAndSharedEdgesHaveSingleHitTarget() {
      assertFalse(EnumDropdownGeometry.hit(20, 39, 10, 100, 30, 16, 40, 60));
      assertTrue(EnumDropdownGeometry.hit(20, 40, 10, 100, 30, 16, 40, 60));
      assertFalse(EnumDropdownGeometry.hit(20, 46, 10, 100, 30, 16, 40, 60));
      assertTrue(EnumDropdownGeometry.hit(20, 46, 10, 100, 46, 16, 40, 60));
      assertFalse(EnumDropdownGeometry.hit(20, 60, 10, 100, 46, 16, 40, 60));
      assertFalse(EnumDropdownGeometry.hit(Double.NaN, 50, 10, 100, 46, 16, 40, 60));
   }

   @Test void optionCullingUsesDropdownOriginAndRetainsPartialRowsAndHoverBleed() {
      int top = -20;
      int height = 16;
      int clipTop = 16;
      int clipBottom = 65;
      assertTrue(EnumDropdownGeometry.optionOutsideClip(top, 16, height, clipTop, clipBottom));
      assertFalse(EnumDropdownGeometry.optionOutsideClip(top, 32, height, clipTop, clipBottom));
      assertFalse(EnumDropdownGeometry.optionOutsideClip(top, 80, height, clipTop, clipBottom));
      assertTrue(EnumDropdownGeometry.optionOutsideClip(top, 96, height, clipTop, clipBottom));
      assertFalse(EnumDropdownGeometry.optionOutsideClip(50, 16, height, clipTop, clipBottom));
      assertTrue(EnumDropdownGeometry.optionOutsideClip(51, 16, height, clipTop, clipBottom));
      assertTrue(EnumDropdownGeometry.optionOutsideClip(0, 16, height, 30, 30));
      assertTrue(EnumDropdownGeometry.optionOutsideClip(0, 16, 0, clipTop, clipBottom));
   }

   @Test void visibleIndicesAndCyclingDoNotDependOnEnumOrdinals() {
      List<String> visible = List.of("first", "third");
      assertEquals(1, EnumDropdownGeometry.selectedIndex(visible, "third"));
      assertEquals(-1, EnumDropdownGeometry.selectedIndex(visible, "hidden"));
      assertEquals("third", EnumDropdownGeometry.next(visible, "first"));
      assertEquals("first", EnumDropdownGeometry.next(visible, "third"));
      assertEquals("first", EnumDropdownGeometry.next(visible, "hidden"));
      assertEquals("current", EnumDropdownGeometry.next(List.of(), "current"));
   }

   @Test void headerReservesCurrentValueBeforeFittingTheName() {
      assertEquals(36F, EnumDropdownGeometry.labelWidth(60F, 20F));
      assertEquals(0F, EnumDropdownGeometry.labelWidth(30F, 30F));
      assertEquals(0F, EnumDropdownGeometry.labelWidth(30F, 40F));
      assertEquals(60F, EnumDropdownGeometry.labelWidth(60F, 0F));
      assertEquals(0F, EnumDropdownGeometry.labelWidth(Float.NaN, 20F));
      assertEquals(0F, EnumDropdownGeometry.labelWidth(60F, Float.POSITIVE_INFINITY));
      assertEquals(0F, EnumDropdownGeometry.labelWidth(60F, -1F));
      for (int width = 1; width <= 150; width++) {
         for (int value = 0; value <= width; value++) {
            float name = EnumDropdownGeometry.labelWidth(width, value);
            assertTrue(name >= 0F && name + value <= width);
         }
      }
   }

   @Test void longValuesCannotConsumeTheEntireNamedHeader() {
      assertEquals(28F, EnumDropdownGeometry.valueBudget(60F, 80F));
      assertEquals(46F, EnumDropdownGeometry.valueBudget(60F, 10F));
      assertEquals(28F, EnumDropdownGeometry.valueBudget(60F, Float.NaN));
      assertEquals(60F, EnumDropdownGeometry.valueBudget(60F, 0F));
      assertEquals(19F, EnumDropdownGeometry.valueBudget(19F, 60F));
      assertEquals(0F, EnumDropdownGeometry.valueBudget(Float.NaN, 20F));
      for (int available = 20; available <= 200; available++) {
         for (int name = 1; name <= 240; name++) {
            float budget = EnumDropdownGeometry.valueBudget(available, name);
            float reserved = Math.min(name, (available - 4F) / 2F);
            assertTrue(budget >= 0F);
            assertTrue(EnumDropdownGeometry.labelWidth(available, budget) >= reserved);
            assertEquals(available - 4F, budget + reserved);
         }
      }
   }

   @Test void chevronAndRightClickOpenWithoutCycling() {
      assertTrue(EnumDropdownGeometry.expandHeader(0, true, 85, 100));
      assertFalse(EnumDropdownGeometry.expandHeader(0, true, 60, 100));
      assertFalse(EnumDropdownGeometry.expandHeader(0, false, 85, 100));
      assertTrue(EnumDropdownGeometry.expandHeader(1, false, 60, 100));
   }
}
