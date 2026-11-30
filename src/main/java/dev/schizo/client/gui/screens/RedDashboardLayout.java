package dev.schizo.client.gui.screens;

/** Pure shared geometry for the full-viewport red dashboard. */
record RedDashboardLayout(int width, int height, int tabs) {
   static final int GAP = 7, CARD_HEIGHT = 53, STRIDE = CARD_HEIGHT + GAP, TOOLS = 6;
   record Rect(int x, int y, int w, int h) {
      int right() { return x + w; }
      int bottom() { return y + h; }
      double centerX() { return x + w / 2.0; }
      double centerY() { return y + h / 2.0; }
      boolean contains(double px, double py) {
         return px >= x && px < right() && py >= y && py < bottom();
      }
   }
   RedDashboardLayout {
      width = Math.max(1, width);
      height = Math.max(1, height);
      tabs = Math.max(1, tabs);
   }
   boolean usable() { return width >= 340 && height >= 225; }
   int left() { return 12; }
   int right() { return width - 12; }
   int span() { return Math.max(1, right() - left()); }
   int navY() { return 48; }
   int contentY() { return 82; }
   int listY(boolean home) { return contentY() + (home ? 64 : 24); }
   int listBottom() { return height - 38; }
   Rect search() {
      int w = Math.min(290, Math.max(120, span() * 43 / 100));
      return new Rect(right() - w, 12, w, 26);
   }
   Rect tab(int i) {
      int start = left() + span() * i / tabs;
      int end = left() + span() * (i + 1) / tabs;
      return new Rect(start, navY(), Math.max(1, end - start - 3), 24);
   }
   Rect tool(int i) {
      int start = left() + span() * i / TOOLS;
      int end = left() + span() * (i + 1) / TOOLS;
      return new Rect(start, height - 30, Math.max(1, end - start - 4), 22);
   }
   Rect list(boolean home) {
      return new Rect(left(), listY(home), span(), Math.max(0, listBottom() - listY(home)));
   }
   int columns() { return span() >= 880 ? 4 : span() >= 590 ? 3 : 2; }
   int maxScroll(int count, boolean home) {
      int rows = (Math.max(0, count) + columns() - 1) / columns();
      int content = Math.max(0, rows * STRIDE - GAP);
      return Math.max(0, content - list(home).h());
   }
   Rect card(int index, int scroll, int entryOffset, boolean home) {
      int column = index % columns(), row = index / columns();
      int available = span() - 4 - GAP * (columns() - 1);
      int x = left() + column * GAP + available * column / columns();
      int w = available * (column + 1) / columns() - available * column / columns();
      return new Rect(x, listY(home) + row * STRIDE - scroll + entryOffset, w, CARD_HEIGHT);
   }
   Rect favorite(Rect r) { return new Rect(r.right() - 23, r.y() + 5, 18, 15); }
   Rect settings(Rect r) { return new Rect(r.right() - 59, r.bottom() - 21, 53, 16); }
   Rect details() {
      return new Rect(left(), contentY() + 25, span(), Math.max(1, listBottom() - contentY() - 25));
   }
   Rect back() { return new Rect(left(), contentY(), 64, 20); }
}
