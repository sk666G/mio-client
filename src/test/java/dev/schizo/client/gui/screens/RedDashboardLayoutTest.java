package dev.schizo.client.gui.screens;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RedDashboardLayoutTest {
   @Test void navigationAndCardsStayInsideUsableViewports() {
      for(int w:new int[]{340,440,650,960,1800}) {
         var l=new RedDashboardLayout(w,300,9);
         assertTrue(l.usable());
         for(int i=0;i<9;i++) {
            var r=l.tab(i);
            assertTrue(r.x()>=l.left()&&r.right()<=l.right());
            assertTrue(r.contains(r.centerX(),r.centerY()));
            if(i>0)assertTrue(l.tab(i-1).right()<=r.x());
         }
         for(int i=0;i<l.columns();i++) {
            var r=l.card(i,0,0,false);
            assertTrue(r.right()<=l.right());
            assertTrue(r.contains(l.settings(r).centerX(),l.settings(r).centerY()));
            assertTrue(r.contains(l.favorite(r).centerX(),l.favorite(r).centerY()));
            if(i>0)assertTrue(l.card(i-1,0,0,false).right()<r.x());
         }
         assertTrue(l.list(false).bottom()<l.tool(0).y());
      }
   }
   @Test void scrollingReachesLastRowWithoutOvershoot() {
      var l=new RedDashboardLayout(440,300,9);
      for(boolean home:new boolean[]{false,true}) {
         int max=l.maxScroll(31,home);
         assertTrue(max>0);
         assertEquals(l.list(home).bottom(),l.card(30,max,0,home).bottom());
         assertEquals(0,l.maxScroll(0,home));
      }
   }
   @Test void renderedMotionOffsetAlsoDefinesHitGeometry() {
      var l=new RedDashboardLayout(440,300,9);
      var initial=l.card(4,22,10,false);
      var settled=l.card(4,22,0,false);
      assertEquals(10,initial.y()-settled.y());
      assertTrue(initial.contains(initial.centerX(),initial.centerY()));
      assertFalse(initial.contains(initial.x(),initial.bottom()));
      assertFalse(new RedDashboardLayout(100,100,9).usable());
   }
}
