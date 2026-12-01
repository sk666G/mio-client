package dev.schizo.client.modules.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeystrokesGeometryTest {
   @Test void allVisibleKeysFitWithoutOverlappingForEveryOptionCombination() {
      for (boolean jump : new boolean[]{false,true}) {
         for (boolean mouse : new boolean[]{false,true}) {
            int count=0;
            for (int i=0;i<7;i++) {
               if (!KeystrokesGeometry.visible(i,jump,mouse)) continue;
               count++;
               int x=KeystrokesGeometry.x(i), y=KeystrokesGeometry.y(i,jump);
               int w=KeystrokesGeometry.width(i), h=KeystrokesGeometry.CELL;
               assertTrue(x>=0 && y>=0);
               assertTrue(x+w<=KeystrokesGeometry.WIDTH);
               assertTrue(y+h<=KeystrokesGeometry.height(jump,mouse));
               for (int j=0;j<i;j++) {
                  if (!KeystrokesGeometry.visible(j,jump,mouse)) continue;
                  int ox=KeystrokesGeometry.x(j), oy=KeystrokesGeometry.y(j,jump);
                  int ow=KeystrokesGeometry.width(j);
                  assertTrue(x+w<=ox || ox+ow<=x || y+h<=oy || oy+h<=y);
               }
            }
            assertEquals(4+(jump?1:0)+(mouse?2:0),count);
         }
      }
   }

   @Test void mouseRowMovesUpWhenJumpIsHidden() {
      assertEquals(48,KeystrokesGeometry.y(5,false));
      assertEquals(72,KeystrokesGeometry.y(5,true));
      assertEquals(46,KeystrokesGeometry.height(false,false));
      assertEquals(94,KeystrokesGeometry.height(true,true));
   }
}
