package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudToolbarTest {
   @Test void everyButtonUsesSameDrawAndHitBoundsAcrossLayouts() {
      for (int width : new int[]{240, 320, 640, 1920}) {
         var layout = HudToolbar.layout(width, 400, true);
         assertTrue(layout.visible());
         assertTrue(layout.x() >= 0 && layout.y() >= 0);
         for (var action : HudToolbar.ACTIONS) {
            var cell = layout.cell(action);
            assertEquals(action, layout.hit(cell.x() + 1, cell.y() + 1));
            assertNull(layout.hit(cell.x() + cell.width(), cell.y() + 1));
            assertTrue(cell.x() + cell.width() <= width);
            assertTrue(cell.y() + cell.height() <= 400);
         }
         assertNull(layout.hit(layout.x() + 1, layout.y() + 1));
      }
   }

   @Test void directHitMatchesReferenceScanIncludingFractionalBoundaries() {
      for (int width : new int[]{240,320,427,640,1920}) {
         var layout = HudToolbar.layout(width,400,true);
         for (double y = layout.y()-0.5; y <= layout.y()+layout.height()+0.5; y += 0.5) {
            for (double x = layout.x()-0.5; x <= layout.x()+layout.width()+0.5; x += 0.5) {
               HudToolbar.Action expected = null;
               if (layout.contains(x,y)) {
                  for (var action : HudToolbar.ACTIONS) {
                     if (layout.cell(action).contains(x,y)) { expected = action; break; }
                  }
               }
               assertEquals(expected, layout.hit(x,y));
            }
         }
         assertNull(layout.hit(Double.NaN,layout.y()));
         assertNull(layout.hit(layout.x(),Double.POSITIVE_INFINITY));
      }
   }

   @Test void disabledCellsStayReadableAcrossSupportedDarkSurfaces() {
      for (int panel = 0; panel <= 96; panel += 4) {
         for (int row = 0; row <= 96; row += 4) {
            int p = 0xff000000 | panel * 0x010101;
            int r = 0xff000000 | row * 0x010101;
            var theme = new StudioScreenTheme(0xff000000, p, r, r, r, 0xffa855f7);
            int surface = HudToolbar.disabledSurface(theme);
            int label = HudToolbar.disabledLabelColor(surface);
            assertTrue(StudioScreenTheme.contrast(label, surface) >= 4.5);
            assertNotEquals(0xffeeeeef, label);
            assertEquals(0xff, surface >>> 24);
            assertTrue((surface & 255) >= Math.min(panel, row));
            assertTrue((surface & 255) <= Math.max(panel, row));
         }
      }
      var theme = new StudioScreenTheme(0xff000000, 0xff13141a, 0xff21222a,
         0xff303139, 0xff382545, 0xffa855f7);
      assertNotEquals(theme.panel(), HudToolbar.disabledSurface(theme));
      assertNotEquals(theme.row(), HudToolbar.disabledSurface(theme));
      assertEquals(0xffb8b9c7, HudToolbar.disabledLabelColor(HudToolbar.disabledSurface(theme)));
   }

   @Test void headerPrioritizesSelectionAndScaleBeforeOptionalHints() {
      java.util.function.ToIntFunction<String> measure = value -> value.length() * 6;
      String full = HudToolbar.headerTitle(1, 125, 300, measure);
      assertEquals("HUD TOOLS | 1 selected | 125%", full);
      assertEquals("1 selected | 125%", HudToolbar.headerTitle(1, 125, 110, measure));
      assertEquals("HUD TOOLS | 0 selected", HudToolbar.headerTitle(0, null, 300, measure));
      assertEquals("F6: tools | T: hide", HudToolbar.headerHint(false, 300, measure.applyAsInt(full), measure));
      assertEquals("F6 / T", HudToolbar.headerHint(false, 100, 50, measure));
      assertEquals("", HudToolbar.headerHint(false, 100, 90, measure));
      assertEquals("Enter / Esc", HudToolbar.headerHint(true, 130, 50, measure));
      for (int available = 1; available <= 480; available++) {
         for (int titleWidth = 0; titleWidth <= available; titleWidth++) {
            for (boolean focused : new boolean[]{false, true}) {
               String hint = HudToolbar.headerHint(focused, available, titleWidth, measure);
               if (!hint.isEmpty()) assertTrue(titleWidth + 8 + measure.applyAsInt(hint) <= available);
            }
         }
      }
   }

   @Test void reservesToolbarSpaceInPanelCoordinates() {
      for (int width : new int[]{180,240,320,427,640,1920}) {
         for (int height : new int[]{140,180,240,400,1080}) {
            for (double scale : new double[]{0.5,0.75,1,1.25,1.5,2,3}) {
               var layout = HudToolbar.layout(width,height,true);
               int workspace = HudToolbar.panelWorkspaceHeight(layout,height,scale);
               int bottom = layout.visible() ? layout.y()-4 : height;
               assertTrue(workspace >= 0);
               assertTrue(workspace * scale <= bottom);
               assertTrue((workspace+1) * scale > bottom);
            }
         }
      }
      assertEquals(0,HudToolbar.panelWorkspaceHeight(HudToolbar.layout(400,240,true),240,0));
      assertEquals(240,HudToolbar.panelWorkspaceHeight(HudToolbar.layout(400,240,false),240,1));
   }

   @Test void hidesWhenRequestedOrViewportIsTooSmall() {
      assertFalse(HudToolbar.layout(800,600,false).visible());
      assertFalse(HudToolbar.layout(120,100,true).visible());
      assertNull(HudToolbar.layout(120,100,true).hit(0,0));
   }

   @Test void actionsRequireSelectionAndAvailableHistory() {
      assertTrue(HudToolbar.Action.GRID.enabled(0,false,false));
      assertFalse(HudToolbar.Action.UNDO.enabled(3,false,true));
      assertTrue(HudToolbar.Action.REDO.enabled(0,false,true));
      assertFalse(HudToolbar.Action.LEFT.enabled(1,true,true));
      assertTrue(HudToolbar.Action.CENTER_Y.enabled(2,false,false));
      assertFalse(HudToolbar.Action.DISTRIBUTE_X.enabled(2,true,true));
      assertTrue(HudToolbar.Action.DISTRIBUTE_Y.enabled(3,false,false));
      assertFalse(HudToolbar.Action.BACKGROUND.enabled(3,true,true));
      assertFalse(HudToolbar.Action.POSITION.enabled(0,true,true));
      assertTrue(HudToolbar.Action.POSITION.enabled(1,false,false));
      assertFalse(HudToolbar.Action.POSITION.enabled(2,true,true));
   }

   @Test void verticalNavigationFollowsVisualRows() {
      assertEquals(7, HudToolbar.nextEnabledRow(2,1,16,5,i->true));
      assertEquals(2, HudToolbar.nextEnabledRow(7,-1,16,5,i->true));
      assertEquals(15, HudToolbar.nextEnabledRow(12,1,16,5,i->true));
      assertEquals(0, HudToolbar.nextEnabledRow(15,1,16,5,i->true));
      assertEquals(6, HudToolbar.nextEnabledRow(2,1,16,5,i->i==2||i==6||i==8));
      assertEquals(12, HudToolbar.nextEnabledRow(2,1,16,5,i->i==2||i==12));
      assertEquals(2, HudToolbar.nextEnabledRow(2,1,16,5,i->i==2));
      assertEquals(-1, HudToolbar.nextEnabledRow(2,1,16,5,i->false));
      assertEquals(3, HudToolbar.nextEnabledRow(2,1,16,5,i->i==3));
      assertEquals(-1, HudToolbar.nextEnabledRow(2,1,16,0,i->true));
   }

   @Test void keyboardTraversalSkipsDisabledAndWraps() {
      java.util.function.IntPredicate allowed=i -> i==0 || i==4;
      assertEquals(0,HudToolbar.nextEnabled(-1,1,6,allowed));
      assertEquals(4,HudToolbar.nextEnabled(0,1,6,allowed));
      assertEquals(0,HudToolbar.nextEnabled(4,1,6,allowed));
      assertEquals(4,HudToolbar.nextEnabled(0,-1,6,allowed));
      assertEquals(-1,HudToolbar.nextEnabled(2,1,6,i->false));
      assertEquals(-1,HudToolbar.nextEnabled(-1,1,0,allowed));
   }
}
