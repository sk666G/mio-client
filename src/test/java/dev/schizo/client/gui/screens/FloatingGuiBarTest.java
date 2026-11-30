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
}
