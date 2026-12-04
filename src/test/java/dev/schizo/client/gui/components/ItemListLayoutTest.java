package dev.schizo.client.gui.components;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class ItemListLayoutTest {
   @Test
   void fractionalWheelInputAccumulatesAndKeepsDrawingAndSelectionAligned() {
      double position = 0D;
      for (int i = 0; i < 4; i++) position = ItemListLayout.scrollBy(position, -0.25D, 20);
      assertEquals(1D, position, 0D);
      int visible = ItemListLayout.visibleOffset(position, 20);
      assertEquals(1, visible);
      assertEquals(1, ItemListLayout.entryAt(0, visible, 20));
      position = ItemListLayout.scrollBy(position, 0.25D, 20);
      assertEquals(0.75D, position, 0D);
      assertEquals(1, ItemListLayout.visibleOffset(position, 20));
      assertEquals(0D, ItemListLayout.scrollBy(position, 0.75D, 20), 0D);
   }

   @Test
   void wheelInputClampsAtEndsAndAfterFilteringWithoutStoringOverscroll() {
      assertEquals(12D, ItemListLayout.scrollBy(11.9D, -Double.MAX_VALUE, 20), 0D);
      assertEquals(11.75D, ItemListLayout.scrollBy(12D, 0.25D, 20), 0D);
      assertEquals(0D, ItemListLayout.scrollBy(12D, 0D, 4), 0D);
      assertEquals(2D, ItemListLayout.scrollBy(2D, Double.NaN, 20), 0D);
      assertEquals(0, ItemListLayout.visibleOffset(Double.NaN, 20));
      assertEquals(0D, ItemListLayout.scrollBy(2D, Double.MAX_VALUE, 20), 0D);
      assertEquals(3, ItemListLayout.visibleOffset(ItemListLayout.scrollBy(2D, -1D, 20), 20));
   }

   @Test
   void onlyPrimaryClicksSelectEntries() {
      assertEquals(4, ItemListLayout.selectionAt(0, 15.99, 4, 12));
      assertEquals(5, ItemListLayout.selectionAt(0, 16, 4, 12));
      assertEquals(-1, ItemListLayout.selectionAt(1, 15.99, 4, 12));
      assertEquals(-1, ItemListLayout.selectionAt(2, 15.99, 4, 12));
      assertEquals(-1, ItemListLayout.selectionAt(0, -0.01, 4, 12));
      assertEquals(-1, ItemListLayout.selectionAt(0, 128, 4, 12));
   }

   @Test
   void emptyRowsAndOutsideClicksHaveNoSelection() {
      assertEquals(-1, ItemListLayout.entryAt(16, 4, 5));
      assertEquals(4, ItemListLayout.entryAt(15.99, 4, 5));
      assertEquals(-1, ItemListLayout.entryAt(-0.5, 0, 10));
      assertEquals(-1, ItemListLayout.entryAt(128, 0, 10));
   }

   @Test
   void clicksRejectRowsNotYetRenderedAfterScrollingOrFiltering() {
      var current = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
      var rendered = current.subList(0, 8);
      assertEquals("a", ItemListLayout.selectionFromRenderedRows(0, 0, 0, current, 0, rendered, x -> true));
      assertNull(ItemListLayout.selectionFromRenderedRows(0, 0, 1, current, 0, rendered, x -> true));
      assertNull(ItemListLayout.selectionFromRenderedRows(0, 0, 0, List.of("b", "a"), 0, rendered, x -> true));
      assertNull(ItemListLayout.selectionFromRenderedRows(0, 0, 0, current, 0, rendered, x -> !x.equals("a")));
      assertNull(ItemListLayout.selectionFromRenderedRows(0, 0, 0, current, -1, List.of(), x -> true));
      assertNull(ItemListLayout.selectionFromRenderedRows(1, 0, 0, current, 0, rendered, x -> true));
      assertEquals("b", ItemListLayout.selectionFromRenderedRows(0, 0, 1, current, 1, current.subList(1, 9), x -> true));
      assertNull(ItemListLayout.selectionFromRenderedRows(0, 16, 0, current, 0, List.of("a"), x -> true));
   }

   @Test
   void listPointerUsesTheVisibleHalfOpenClipAndRejectsInvalidCoordinates() {
      assertTrue(ItemListLayout.hit(10, 25, 10, 90, 20, 128, 25, 80));
      assertTrue(ItemListLayout.hit(99.99, 79.99, 10, 90, 20, 128, 25, 80));
      assertFalse(ItemListLayout.hit(100, 25, 10, 90, 20, 128, 25, 80));
      assertFalse(ItemListLayout.hit(10, 24.99, 10, 90, 20, 128, 25, 80));
      assertFalse(ItemListLayout.hit(10, 80, 10, 90, 20, 128, 25, 80));
      assertFalse(ItemListLayout.hit(10, 25, 10, 90, 20, 128, 80, 80));
      assertFalse(ItemListLayout.hit(Double.NaN, 25, 10, 90, 20, 128, 25, 80));
   }

   @Test
   void truncationKeepsWholeCodePointsAndFitsTheAvailableWidth() {
      assertEquals("", ItemListLayout.fitLabel("hello", 2, String::length));
      assertEquals("hello", ItemListLayout.fitLabel("hello", 5, String::length));
      assertEquals("A...", ItemListLayout.fitLabel("A😀long", 5, String::length));
      assertEquals("A😀...", ItemListLayout.fitLabel("A😀long", 6, String::length));
   }

   @Test void boundedFittingRetainsLegacyTrimAndRejectsInvalidWidth() {
      assertEquals("A...",ItemListLayout.fitLabel("A   long",4,String::length));
      assertEquals("",ItemListLayout.fitLabel("A",Float.NaN,String::length));
      var count=new java.util.concurrent.atomic.AtomicInteger();
      String result=ItemListLayout.fitLabel("x".repeat(10000),20,text->{count.incrementAndGet();return text.length();});
      assertEquals(20,result.length());
      org.junit.jupiter.api.Assertions.assertTrue(count.get()<=17);
   }
}
