package dev.schizo.client.gui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
