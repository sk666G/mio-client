package dev.schizo.client.gui.screens;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModuleKeyboardNavigationTest {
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
