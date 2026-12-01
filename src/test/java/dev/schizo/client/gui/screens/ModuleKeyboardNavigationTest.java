package dev.schizo.client.gui.screens;

import java.util.List;
import org.lwjgl.glfw.GLFW;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModuleKeyboardNavigationTest {
   @Test void lostFocusConsumesOnlyAddressedNavigationActions() {
      for (int key : new int[]{GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT,
         GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE,
         GLFW.GLFW_KEY_ESCAPE}) {
         assertTrue(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(key, false));
      }
      assertFalse(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(GLFW.GLFW_KEY_TAB, false));
      assertFalse(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(GLFW.GLFW_KEY_F, true));
      assertFalse(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(GLFW.GLFW_KEY_1, true));
      assertFalse(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(GLFW.GLFW_KEY_LEFT, true));
      assertTrue(ModuleKeyboardNavigation.consumeInvalidatedFocusKey(GLFW.GLFW_KEY_ESCAPE, true));
   }

   @Test void navigationWrapsInBothDirections() {
      var rows = List.of("a", "b", "c");
      assertEquals("a", ModuleKeyboardNavigation.move(rows, "c", 1));
      assertEquals("c", ModuleKeyboardNavigation.move(rows, "a", -1));
      assertEquals("b", ModuleKeyboardNavigation.move(rows, "a", 1));
   }

   @Test void missingFocusAndEmptyFiltersAreSafe() {
      var rows = List.of("a", "c");
      assertEquals("a", ModuleKeyboardNavigation.move(rows, "b", 1));
      assertEquals("c", ModuleKeyboardNavigation.move(rows, "b", -1));
      assertNull(ModuleKeyboardNavigation.move(List.of(), "b", 1));
      assertEquals("a", ModuleKeyboardNavigation.move(rows, null, 1));
   }
}
