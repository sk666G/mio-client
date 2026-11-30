package dev.schizo.client.gui.screens;

/** Responsive geometry shared by the rendered frame and every pointer path. */
record RedDashboardLayout(int width, int height, int tabs, int lineHeight, int offsetY) {
   static final int GAP=7, TOOLS=6, FILTERS=3;
   record Rect(int x,int y,int w,int h) {
      int right(){return x+w;}
      int bottom(){return y+h;}
      double centerX(){return x+w/2.0;}
      double centerY(){return y+h/2.0;}
      boolean contains(double px,double py){return px>=x&&px<right()&&py>=y&&py<bottom();}
   }
   RedDashboardLayout(int width,int height,int tabs){this(width,height,tabs,9,0);}
   RedDashboardLayout {
      width=Math.max(1,width);
      height=Math.max(1,height);
      tabs=Math.max(1,tabs);
      lineHeight=Math.max(7,Math.min(64,lineHeight));
      offsetY=Math.max(0,Math.min(12,offsetY));
   }
   boolean sameSize(RedDashboardLayout other){
      return other!=null&&width==other.width&&height==other.height&&tabs==other.tabs&&lineHeight==other.lineHeight;
   }
   boolean usable(){return width>=340&&height>=225&&listBottom()-listY(false)>=lineHeight+8;}
   Rect frame(){
      int mx=Math.max(8,Math.min(24,width/35));
      return new Rect(mx,8+offsetY,Math.max(1,width-2*mx),Math.max(1,height-16));
   }
   int left(){return frame().x()+10;}
   int right(){return frame().right()-10;}
   int span(){return Math.max(1,right()-left());}
   int logoY(){return frame().y()+9;}
   int logoSubtitleY(){return logoY()+Math.max(17,(int)Math.ceil(lineHeight*1.7)+3);}
   int navY(){return Math.max(logoSubtitleY()+lineHeight+4,search().bottom()+4);}
   int navHeight(){return Math.max(24,lineHeight+9);}
   int contentY(){return navY()+navHeight()+9;}
   int heroHeight(){return Math.max(39,10+(int)Math.ceil(lineHeight*1.5)+lineHeight+4);}
   int filterHeight(){return Math.max(18,lineHeight+7);}
   int filterY(boolean home){return contentY()+(home?heroHeight()+5:0);}
   int listY(boolean home){return filterY(home)+filterHeight()+6;}
   Rect filter(int i,boolean home){
      int w=Math.min(64,Math.max(42,span()/7));
      return new Rect(right()-FILTERS*(w+3)+i*(w+3)+3,filterY(home),w,filterHeight());
   }
   int toolHeight(){return Math.max(22,lineHeight+10);}
   int toolY(){return frame().bottom()-toolHeight()-8;}
   int listBottom(){return toolY()-9;}
   int controlHeight(){return Math.max(16,lineHeight+6);}
   int cardHeight(){return Math.max(48,17+2*lineHeight+controlHeight());}
   int stride(){return cardHeight()+GAP;}
   Rect search(){
      int w=Math.min(290,Math.max(108,span()*43/100));
      return new Rect(right()-w,logoY(),w,Math.max(26,lineHeight+12));
   }
   Rect tab(int i){
      int a=left()+span()*i/tabs,b=left()+span()*(i+1)/tabs;
      return new Rect(a,navY(),Math.max(1,b-a-3),navHeight());
   }
   Rect tool(int i){
      int a=left()+span()*i/TOOLS,b=left()+span()*(i+1)/TOOLS;
      return new Rect(a,toolY(),Math.max(1,b-a-4),toolHeight());
   }
   Rect list(boolean home){return new Rect(left(),listY(home),span(),Math.max(0,listBottom()-listY(home)));}
   int columns(){return span()>=880?4:span()>=590?3:2;}
   int maxScroll(int count,boolean home){
      int rows=(Math.max(0,count)+columns()-1)/columns();
      return Math.max(0,Math.max(0,rows*stride()-GAP)-list(home).h());
   }
   Rect card(int index,int scroll,int entryOffset,boolean home){
      int column=index%columns(),row=index/columns();
      int available=span()-4-GAP*(columns()-1);
      int x=left()+column*GAP+available*column/columns();
      int w=available*(column+1)/columns()-available*column/columns();
      return new Rect(x,listY(home)+row*stride()-scroll+entryOffset,w,cardHeight());
   }
   Rect favorite(Rect r){
      int w=Math.max(18,lineHeight+5);
      return new Rect(r.right()-w-5,r.y()+4,w,Math.max(15,lineHeight+3));
   }
   Rect settings(Rect r){
      int w=Math.min(r.w()/2,Math.max(53,lineHeight*5+8));
      return new Rect(r.right()-w-6,r.bottom()-controlHeight()-5,w,controlHeight());
   }
   Rect details(){
      int y=contentY()+Math.max(25,lineHeight+15);
      return new Rect(left(),y,span(),Math.max(1,listBottom()-y));
   }
   Rect back(){return new Rect(left(),contentY(),Math.max(64,lineHeight*5+8),Math.max(20,lineHeight+8));}
}
