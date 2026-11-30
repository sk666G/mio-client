package dev.schizo.client.gui.screens;

import java.util.List;

/** Focus moves through the current eligible rows, never through stale indices. */
final class ModuleKeyboardNavigation {
   private ModuleKeyboardNavigation() {}

   static <T> T move(List<T> rows, T focused, int direction) {
      if (rows.isEmpty()) return null;
      int index = focused == null ? -1 : rows.indexOf(focused);
      if (index < 0) return rows.get(direction < 0 ? rows.size() - 1 : 0);
      return rows.get(Math.floorMod(index + (direction < 0 ? -1 : 1), rows.size()));
   }
}
