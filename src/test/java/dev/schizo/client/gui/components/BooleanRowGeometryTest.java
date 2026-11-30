package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.schizo.client.gui.components.BooleanRowGeometry.Action.*;

class BooleanRowGeometryTest {
   @Test void labelAndControlsDoNotOverlap() {
      for (int w = 70; w <= 180; w++) {
         float labelEnd = BooleanRowGeometry.LEFT + BooleanRowGeometry.labelWidth(w, false, true);
         float toggleLeft = BooleanRowGeometry.toggleLeft(w, true);
         assertTrue(labelEnd < toggleLeft);
         assertTrue(toggleLeft + BooleanRowGeometry.TOGGLE_WIDTH < BooleanRowGeometry.expansionLeft(w));
         assertTrue(BooleanRowGeometry.LEFT + BooleanRowGeometry.labelWidth(w, true, true)
            < BooleanRowGeometry.expansionLeft(w));
         assertTrue(BooleanRowGeometry.LEFT + BooleanRowGeometry.labelWidth(w, false, false)
            < BooleanRowGeometry.toggleLeft(w, false));
      }
   }

   @Test void clippedBooleanRowsNeverReceiveInvisibleOrAdjacentPresses() {
      assertFalse(BooleanRowGeometry.hitRow(20, 39, 10, 100, 30, 16, 40, 60));
      assertTrue(BooleanRowGeometry.hitRow(20, 40, 10, 100, 30, 16, 40, 60));
      assertFalse(BooleanRowGeometry.hitRow(20, 46, 10, 100, 30, 16, 40, 60));
      assertTrue(BooleanRowGeometry.hitRow(20, 46, 10, 100, 46, 16, 40, 60));
      assertFalse(BooleanRowGeometry.hitRow(20, 60, 10, 100, 46, 16, 40, 60));
      assertFalse(BooleanRowGeometry.hitRow(110, 50, 10, 100, 46, 16, 40, 60));
      assertFalse(BooleanRowGeometry.hitRow(20, 50, 10, 100, 46, 16, 50, 50));
      assertFalse(BooleanRowGeometry.hitRow(Double.NaN, 50, 10, 100, 46, 16, 40, 60));
   }

   @Test void invalidWidthsCannotToggleOrExpand() {
      assertEquals(NONE, BooleanRowGeometry.action(0, false, false, true, 10, Float.NaN));
      assertEquals(NONE, BooleanRowGeometry.action(1, true, true, true, 10, Float.POSITIVE_INFINITY));
      assertEquals(NONE, BooleanRowGeometry.action(0, true, true, true, 0, 0));
   }

   @Test void refinedDependenciesSeparateToggleAndExpansion() {
      assertEquals(TOGGLE, BooleanRowGeometry.action(0, false, true, true, 50, 100));
      assertEquals(EXPAND, BooleanRowGeometry.action(0, false, true, true, 80, 100));
      assertEquals(EXPAND, BooleanRowGeometry.action(1, false, true, true, 50, 100));
      assertEquals(TOGGLE, BooleanRowGeometry.action(0, false, false, true, 85, 100));
      assertEquals(NONE, BooleanRowGeometry.action(1, false, false, true, 85, 100));
   }

   @Test void groupsNeverToggleAndLegacySemanticsRemain() {
      assertEquals(EXPAND, BooleanRowGeometry.action(0, true, true, true, 20, 100));
      assertEquals(NONE, BooleanRowGeometry.action(0, true, true, false, 20, 100));
      assertEquals(EXPAND, BooleanRowGeometry.action(1, true, true, false, 20, 100));
      assertEquals(TOGGLE, BooleanRowGeometry.action(0, false, true, false, 85, 100));
      assertEquals(NONE, BooleanRowGeometry.action(0, false, true, true, 100, 100));
      assertEquals(NONE, BooleanRowGeometry.action(0, false, true, true, Double.NaN, 100));
      assertEquals(NONE, BooleanRowGeometry.action(2, false, true, true, 50, 100));
   }
}
