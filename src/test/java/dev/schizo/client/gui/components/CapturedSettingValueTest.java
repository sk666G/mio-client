package dev.schizo.client.gui.components;

import java.awt.Color;
import dev.schizo.client.modules.Keybind;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CapturedSettingValueTest {
   @Test void numericDragAcceptsOwnedWritesButRejectsExternalValueAtRelease() {
      var capture = new CapturedSettingValue<Float>();
      assertFalse(capture.matches(0.1F));
      capture.begin(0.1F);
      assertTrue(capture.matches(0.1F));
      capture.advance(0.25F);
      assertTrue(capture.matches(0.25F));
      assertFalse(capture.matches(0.7F));
      capture.clear();
      assertFalse(capture.matches(0.25F));
      capture.begin(0.7F);
      assertTrue(capture.matches(0.7F));
   }

   @Test void colorDragDetectsExternalRgbaEvenWithoutIntermediateRender() {
      var capture = new CapturedSettingValue<Color>();
      Color initial = new Color(120, 0, 0, 80);
      capture.begin(initial);
      assertTrue(capture.matches(new Color(120, 0, 0, 80)));
      Color owned = new Color(200, 0, 0, 80);
      capture.advance(owned);
      assertTrue(capture.matches(owned));
      assertFalse(capture.matches(new Color(200, 0, 0, 81)));
      assertFalse(capture.matches(Color.BLUE));
      capture.clear();
      capture.advance(Color.BLUE);
      assertFalse(capture.matches(Color.BLUE));
   }

   @Test void keybindCaptureRejectsExternalCodeDeviceAndModeChanges() {
      var capture = new CapturedSettingValue<Keybind>();
      var original = Keybind.toggle(65, false);
      capture.begin(original);
      assertTrue(capture.matches(Keybind.toggle(65, false)));
      assertFalse(capture.matches(original.withCode(66)));
      assertFalse(capture.matches(original.withMouse(true)));
      assertFalse(capture.matches(original.withMode(Keybind.Mode.HOLD)));
      capture.clear();
      assertFalse(capture.matches(original));
   }
}
