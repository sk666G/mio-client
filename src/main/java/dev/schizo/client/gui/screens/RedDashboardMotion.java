package dev.schizo.client.gui.screens;

/** Deterministic staggered entrance math; no clock or renderer ownership. */
final class RedDashboardMotion {
   private RedDashboardMotion(){}
   static float reveal(float page,int index,int columns,int scroll,int stride){
      float t=Float.isFinite(page)?Math.max(0F,Math.min(1F,page)):1F;
      if(t>=1F)return 1F;
      int cols=Math.max(1,columns);
      int row=Math.max(0,index/cols-Math.max(0,scroll)/Math.max(1,stride));
      float delay=Math.min(0.34F,(Math.min(3,row)*0.8F+index%cols)*0.055F);
      float local=Math.max(0F,Math.min(1F,(t-delay)/(1F-delay)));
      float inverse=1F-local;
      return 1F-inverse*inverse*inverse*inverse;
   }
   static int offset(float reveal){return Math.round(13F*(1F-Math.max(0F,Math.min(1F,reveal))));}
   static int openingOffset(float opacity){return Math.round(11F*(1F-Math.max(0F,Math.min(1F,opacity))));}
}
