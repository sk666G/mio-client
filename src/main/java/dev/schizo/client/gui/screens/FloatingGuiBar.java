package dev.schizo.client.gui.screens;

/** Compact search and tool strip independent of floating category geometry. */
record FloatingGuiBar(int x, int searchY, int width, int toolsY) {
   static final int TOOL_COUNT = 6;
   static FloatingGuiBar fit(int viewportWidth, int viewportHeight) {
      int width = Math.max(1, Math.min(620, viewportWidth - 16));
      return new FloatingGuiBar(Math.max(0, (viewportWidth - width) / 2),
         Math.max(0, viewportHeight - 48), width, Math.max(0, viewportHeight - 24));
   }
   /** A temporary search field without a reserved tool row. */
   static FloatingGuiBar searchOnly(int viewportWidth, int viewportHeight) {
      int width = Math.max(1, Math.min(300, viewportWidth - 16));
      return new FloatingGuiBar(Math.max(0, (viewportWidth - width) / 2),
         Math.max(0, viewportHeight - 30), width, viewportHeight);
   }

   private static final int SEARCH_TEXT_INSET = 28;
   private static final int CLEAR_WIDTH = 28;
   private static final int SEARCH_PADDING = 5;

   int right() { return x + width; }
   boolean showsEmblem() { return width >= 80; }
   boolean showsClear() { return width >= 48; }
   int searchTextX() { return x + Math.min(width, showsEmblem() ? SEARCH_TEXT_INSET : SEARCH_PADDING); }
   int clearLeft() { return showsClear() ? right() - CLEAR_WIDTH : right(); }
   int searchTextWidth() { return Math.max(0, clearLeft() - searchTextX() - SEARCH_PADDING); }
   boolean clearHit(double px, double py) {
      return showsClear() && searchHit(px, py) && px >= clearLeft();
   }
   int toolWidth() { return Math.max(1, (width - 4 * (TOOL_COUNT - 1)) / TOOL_COUNT); }
   int toolX(int index) { return x + index * (toolWidth() + 4); }
   boolean searchHit(double px, double py) {
      return px >= x && px < right() && py >= searchY && py < searchY + 22;
   }
   boolean contains(double px, double py) {
      return px >= x && px < right() && py >= searchY && py < toolsY + 21;
   }
   int toolIndex(double px, double py) {
      if (py < toolsY || py >= toolsY + 21) return -1;
      for (int i = 0; i < TOOL_COUNT; i++) {
         if (px >= toolX(i) && px < toolX(i) + toolWidth()) return i;
      }
      return -1;
   }
}
