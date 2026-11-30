package dev.schizo.client.gui.registry;

/** Stable list geometry: filtered rows occupy no space and never receive clicks. */
final class RegistryRowGeometry {
   private RegistryRowGeometry() {}

   static boolean visible(boolean selected, boolean available, boolean matchesSearch) {
      return available ? !selected && matchesSearch : selected;
   }

   static int height(boolean visible, int fontHeight) {
      return visible ? Math.max(16, fontHeight + 4) : 0;
   }

   static boolean hit(boolean visible, double x, double y, int left, int width, int top,
                      int height, int clipTop, int clipBottom) {
      return visible && width > 0 && height > 0 && Double.isFinite(x) && Double.isFinite(y)
         && x >= left && x < (double)left + width
         && y >= Math.max(top, clipTop) && y < Math.min((double)top + height, clipBottom);
   }
}
