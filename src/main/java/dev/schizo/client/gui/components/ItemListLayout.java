package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;

final class ItemListLayout {
   private ItemListLayout() {
   }

   /** Retain fractional wheel input without allowing overscroll or nonfinite state. */
   static double scrollBy(double position, double wheel, int size) {
      int maximum = Math.max(0, Math.max(0, size) - 8);
      double current = Double.isFinite(position) ? Math.clamp(position, 0D, maximum) : 0D;
      if (!Double.isFinite(wheel)) return current;
      return Math.clamp(current - wheel, 0D, maximum);
   }

   /** Drawing and click selection use exactly the same discrete row index. */
   static int visibleOffset(double position, int size) {
      return (int)Math.round(scrollBy(position, 0D, size));
   }

   static int selectionAt(int button, double y, int offset, int size) {
      return button == 0 ? entryAt(y, offset, size) : -1;
   }

   static int entryAt(double y, int offset, int size) {
      if (!(y >= 0 && y < 128) || offset < 0 || offset >= size) {
         return -1;
      }
      int row = (int)y / 16;
      return row < size - offset ? offset + row : -1;
   }

   static String fitLabel(String label, float width, ToDoubleFunction<String> measure) {
      return MeasuredControlText.fit(label,width,measure,true);
   }
}
