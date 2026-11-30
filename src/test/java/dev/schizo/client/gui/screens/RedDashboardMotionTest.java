package dev.schizo.client.gui.screens;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RedDashboardMotionTest {
   @Test void revealIsStaggeredAndMonotonicButSettlesEveryCard(){
      assertTrue(RedDashboardMotion.reveal(.15F,0,3,0,60)>RedDashboardMotion.reveal(.15F,8,3,0,60));
      for(int i=0;i<60;i++){
         float prior=0;
         for(int step=0;step<=100;step++){
            float v=RedDashboardMotion.reveal(step/100F,i,3,0,60);
            assertTrue(v>=prior&&v<=1F);
            prior=v;
         }
         assertEquals(1F,prior);
      }
      assertEquals(13,RedDashboardMotion.offset(0F));
      assertEquals(0,RedDashboardMotion.offset(1F));
      assertEquals(0,RedDashboardMotion.openingOffset(1F));
   }
}
