package dev.schizo.client.gui.components;

import dev.schizo.client.modules.Keybind;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeybindCapturePolicyTest {
   @Test void escapeAndInvalidKeyboardCodesDoNotChangeBinding() {
      Keybind initial = new Keybind(65, Keybind.Mode.HOLD, false);
      assertSame(initial, KeybindCapturePolicy.keyboard(initial, 256));
      assertSame(initial, KeybindCapturePolicy.keyboard(initial, -1));
   }

   @Test void capturePreservesModeAndClearRemovesMouseFlag() {
      Keybind initial = new Keybind(65, Keybind.Mode.HOLD_REVERSE, false);
      Keybind mouse = KeybindCapturePolicy.mouse(initial, 0);
      assertEquals(new Keybind(0, Keybind.Mode.HOLD_REVERSE, true), mouse);
      assertEquals(new Keybind(66, Keybind.Mode.HOLD_REVERSE, false), KeybindCapturePolicy.keyboard(mouse, 66));
      assertEquals(new Keybind(-1, Keybind.Mode.HOLD_REVERSE, false), KeybindCapturePolicy.keyboard(mouse, 261));
      assertSame(mouse, KeybindCapturePolicy.mouse(mouse, -1));
      assertSame(mouse, KeybindCapturePolicy.mouse(mouse, 8));
   }

   @Test void sharedBindingIdentityIncludesDeviceButNotMode() {
      Keybind first = Keybind.toggle(65, false);
      assertTrue(KeybindCapturePolicy.conflicts(first, first.withMode(Keybind.Mode.HOLD)));
      assertFalse(KeybindCapturePolicy.conflicts(first, first.withMouse(true)));
      assertFalse(KeybindCapturePolicy.conflicts(first, first.withCode(66)));
      assertFalse(KeybindCapturePolicy.conflicts(Keybind.UNBOUND, Keybind.UNBOUND));
   }

   @Test void modeCyclingRetainsDeviceAndCode() {
      Keybind start = Keybind.toggle(2, true);
      Keybind hold = KeybindCapturePolicy.nextMode(start);
      assertEquals(new Keybind(2, Keybind.Mode.HOLD, true), hold);
      assertEquals(Keybind.Mode.HOLD_REVERSE, KeybindCapturePolicy.nextMode(hold).mode());
      assertEquals(start, KeybindCapturePolicy.nextMode(KeybindCapturePolicy.nextMode(hold)));
   }
}
