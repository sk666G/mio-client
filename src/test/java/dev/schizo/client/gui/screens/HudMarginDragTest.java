package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudMarginDragTest {
   @Test
   void newHorizontalPressCannotRetainOldVerticalOwnership() {
      var drag = new HudMarginDrag();
      drag.press(false, true, false, true);
      assertTrue(drag.vertical());
      assertEquals(10, drag.distance(590, 600));
      drag.press(true, true, true, false);
      assertTrue(drag.horizontal());
      assertFalse(drag.vertical());
      assertEquals(20, drag.distance(780, 800));
   }

   @Test
   void newPressOutsideMarginsAndReleaseClearOwnership() {
      var drag = new HudMarginDrag();
      drag.press(true, false, false, false);
      assertEquals(12, drag.distance(12, 800));
      drag.press(false, false, true, true);
      assertFalse(drag.horizontal());
      assertFalse(drag.vertical());
      drag.press(false, true, false, false);
      assertTrue(drag.vertical());
      assertEquals(16, drag.distance(16, 600));
      drag.release();
      drag.release();
      assertFalse(drag.horizontal());
      assertFalse(drag.vertical());
   }
}
