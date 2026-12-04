package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FloatingGuiBarTest {
   @Test void allSixToolsUseTheSameGeometryForDrawingAndHitTesting() {
      for (int width : new int[]{320, 480, 720, 1920}) {
         var bar = FloatingGuiBar.fit(width, 250);
         for (int i = 0; i < FloatingGuiBar.TOOL_COUNT; i++) {
            double x = bar.toolX(i) + bar.toolWidth() / 2.0;
            assertTrue(bar.contains(x, bar.toolsY() + 10));
            assertEquals(i, bar.toolIndex(x, bar.toolsY() + 10));
         }
         assertTrue(bar.searchHit(bar.x() + 10, bar.searchY() + 10));
         assertEquals(-1, bar.toolIndex(bar.x() + 10, bar.searchY() + 10));
         assertFalse(bar.contains(bar.right(), bar.searchY()));
      }
   }
   @Test void searchTextAndCompletionNeverEnterTheClearTarget() {
      for (int width : new int[]{36, 64, 80, 320, 640, 1024, 1920}) {
         var bar = FloatingGuiBar.searchOnly(width, 360);
         double y = bar.searchY() + 10;
         assertTrue(bar.searchTextX() >= bar.x());
         assertTrue(bar.searchTextWidth() >= 0);
         if (bar.searchTextWidth() > 0) {
            assertTrue(bar.searchTextX() + bar.searchTextWidth() < bar.clearLeft());
            assertFalse(bar.clearHit(bar.searchTextX() + bar.searchTextWidth(), y));
         }
         if (bar.showsClear()) {
            assertFalse(bar.clearHit(bar.clearLeft() - 0.01, y));
            assertTrue(bar.clearHit(bar.clearLeft(), y));
            assertTrue(bar.clearHit(bar.right() - 0.01, y));
            assertFalse(bar.clearHit(bar.right(), y));
            assertFalse(bar.clearHit(bar.clearLeft(), bar.searchY() - 1));
         }
      }
   }

   @Test void narrowSearchDropsDecorativeEmblemBeforeText() {
      var standard = FloatingGuiBar.searchOnly(320, 360);
      assertTrue(standard.showsEmblem());
      assertEquals(28, standard.searchTextX() - standard.x());
      assertEquals(239, standard.searchTextWidth());

      var compact = FloatingGuiBar.searchOnly(64, 360);
      assertFalse(compact.showsEmblem());
      assertTrue(compact.showsClear());
      assertEquals(10, compact.searchTextWidth());

      var tiny = FloatingGuiBar.searchOnly(24, 360);
      assertFalse(tiny.showsEmblem());
      assertFalse(tiny.showsClear());
      assertEquals(0, tiny.searchTextWidth());
      assertFalse(tiny.clearHit(tiny.x(), tiny.searchY()));
   }
}
