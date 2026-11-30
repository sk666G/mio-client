package dev.schizo.client.gui.components;

/** Hit testing uses current geometry and the actually visible part of the parent. */
final class EnumDropdownGeometry {
   private EnumDropdownGeometry() {}

   static int offset(int index, int rowHeight) {
      return (index + 1) * Math.max(1, rowHeight);
   }

   static boolean hit(double x, double y, float left, float width, float top, float height,
                      float clipTop, float clipBottom) {
      return Double.isFinite(x) && Double.isFinite(y) && width > 0 && height > 0
         && x >= left && x < left + width
         && y >= Math.max(top, clipTop) && y < Math.min(top + height, clipBottom);
   }

   static boolean expandHeader(int button, boolean refined, double localX, float width) {
      return button == 1 || button == 0 && refined && localX >= width - 18;
   }

   static <E> int selectedIndex(java.util.List<E> values, E selected) {
      return values.indexOf(selected);
   }

   static <E> E next(java.util.List<E> values, E current) {
      if (values.isEmpty()) return current;
      return values.get((values.indexOf(current) + 1) % values.size());
   }
}
