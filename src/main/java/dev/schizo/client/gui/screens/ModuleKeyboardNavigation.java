package dev.schizo.client.gui.screens;

import java.util.List;
import org.lwjgl.glfw.GLFW;

/** Focus moves through the current eligible rows, never through stale indices. */
final class ModuleKeyboardNavigation {
   private ModuleKeyboardNavigation() {}

   /** Discard actions addressed to a lost focus owner; Tab can acquire a new owner. */
   static boolean consumeInvalidatedFocusKey(int key, boolean controlDown) {
      if (key == GLFW.GLFW_KEY_ESCAPE) return true;
      if (controlDown) return false;
      return switch (key) {
         case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
              GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> true;
         default -> false;
      };
   }

   static <T> T move(List<T> rows, T focused, int direction) {
      if (rows.isEmpty()) return null;
      int index = focused == null ? -1 : rows.indexOf(focused);
      if (index < 0) return rows.get(direction < 0 ? rows.size() - 1 : 0);
      return rows.get(Math.floorMod(index + (direction < 0 ? -1 : 1), rows.size()));
   }
}
