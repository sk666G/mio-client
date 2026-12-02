package dev.schizo.client.gui.components;

/** Hit testing uses current geometry and the actually visible part of the parent. */
final class EnumDropdownGeometry {
   private EnumDropdownGeometry() {}

   static int offset(int index, int rowHeight) {
      return (index + 1) * Math.max(1, rowHeight);
   }

   /** Convert an animated logical index using the current row height, bounded to actual option rows. */
   static float selectionOffset(float index, int count, int rowHeight) {
      if (!Float.isFinite(index) || count <= 0 || rowHeight <= 0) return 0F;
      return Math.max(0F, Math.min(count - 1F, index)) * rowHeight;
   }

   /** Relative option offsets are measured from the dropdown, not the panel header. */
   static boolean optionOutsideClip(int dropdownTop, int optionOffset, int rowHeight, int clipTop, int clipBottom) {
      return dev.schizo.client.gui.AnimatedRowClip.outsideWithBleed(
         dropdownTop + optionOffset, rowHeight, clipTop, clipBottom, 2);
   }

   static boolean hit(double x, double y, float left, float width, float top, float height,
                      float clipTop, float clipBottom) {
      return Double.isFinite(x) && Double.isFinite(y) && width > 0 && height > 0
         && x >= left && x < left + width
         && y >= Math.max(top, clipTop) && y < Math.min(top + height, clipBottom);
   }

   /**
    * Keep up to half of the usable text area for the setting name.
    * Short names release their unused space to the value; the subsequent
    * label fit can reclaim any width the value does not actually use.
    */
   static float valueBudget(float available, float nameWidth) {
      if (!Float.isFinite(available) || available <= 0F) return 0F;
      // At extremely small widths a single readable field is preferable.
      if (available < 20F || nameWidth == 0F) return available;
      float usable = available - 4F;
      float reserve = Float.isFinite(nameWidth) && nameWidth > 0F
         ? Math.min(nameWidth, usable / 2F) : usable / 2F;
      return usable - reserve;
   }

   /** Leave a gap between the fitted setting name and the current value. */
   static float labelWidth(float available, float valueWidth) {
      if (!Float.isFinite(available) || !Float.isFinite(valueWidth) || available <= 0F || valueWidth < 0F)
         return 0F;
      return Math.max(0F, available - valueWidth - (valueWidth > 0F ? 4F : 0F));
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
