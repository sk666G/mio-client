package dev.schizo.client.gui.components;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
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

   static boolean hit(double x, double y, int left, int width, int top, int height, int clipTop, int clipBottom) {
      return dev.schizo.client.gui.AnimatedRowClip.contains(x, y, left, width, top, height, clipTop, clipBottom);
   }

   /** Refuse a click if scrolling or a catalog/filter update has invalidated the displayed row. */
   static <T> T selectionFromRenderedRows(int button, double y, int currentOffset, List<T> currentRows,
      int renderedOffset, List<T> renderedRows, Predicate<? super T> currentFilter) {
      if (currentOffset != renderedOffset) return null;
      int index = selectionAt(button, y, currentOffset, currentRows.size());
      if (index < 0) return null;
      int row = index - currentOffset;
      if (row >= renderedRows.size()) return null;
      T current = currentRows.get(index);
      return Objects.equals(current, renderedRows.get(row)) && currentFilter.test(current) ? current : null;
   }

   static String fitLabel(String label, float width, ToDoubleFunction<String> measure) {
      return MeasuredControlText.fit(label,width,measure,true);
   }
}
