package dev.schizo.client.gui.components;

import dev.schizo.client.modules.Keybind;

/** Input policy independent of the screen and native input APIs. */
final class KeybindCapturePolicy {
   private KeybindCapturePolicy() {}
   static final int CANCEL = 256;
   static final int CLEAR = 261;

   static Keybind keyboard(Keybind current, int code) {
      if (code == CANCEL || code < 0) return current;
      if (code == CLEAR) return current.withCode(-1).withMouse(false);
      return current.withCode(code).withMouse(false);
   }

   static Keybind mouse(Keybind current, int button) {
      return button >= 0 && button <= 7 ? current.withCode(button).withMouse(true) : current;
   }

   static boolean conflicts(Keybind a, Keybind b) {
      return !a.isUnbound() && !b.isUnbound() && a.code() == b.code() && a.mouse() == b.mouse();
   }

   static Keybind nextMode(Keybind current) {
      var modes = Keybind.Mode.values();
      return current.withMode(modes[(current.mode().ordinal() + 1) % modes.length]);
   }
}
