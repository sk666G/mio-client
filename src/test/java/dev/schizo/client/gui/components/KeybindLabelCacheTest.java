package dev.schizo.client.gui.components;

import dev.schizo.client.modules.Keybind;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KeybindLabelCacheTest {
   @Test void unchangedRowsReuseTheFormattedLabelWithoutResolvingNames() {
      var calls = new AtomicInteger();
      var cache = new KeybindLabelCache(binding -> {
         calls.incrementAndGet();
         return "mouse" + binding.code();
      });
      var binding = Keybind.toggle(4, true);
      String label = cache.format(binding, "beta ", true, Locale.ROOT);
      assertEquals("beta [MOUSE4]", label);
      for (int i = 0; i < 100; i++) {
         assertSame(label, cache.format(Keybind.toggle(4, true), new String("beta "), true, Locale.ROOT));
      }
      assertEquals(1, calls.get());
   }

   @Test void changesToBindingPrefixPresentationOrLocaleInvalidateTheEntry() {
      var calls = new AtomicInteger();
      var cache = new KeybindLabelCache(binding -> {
         calls.incrementAndGet();
         return "key" + binding.code();
      });
      var binding = Keybind.toggle(65, false);
      assertEquals("[KEY65]", cache.format(binding, "", true, Locale.ROOT));
      assertEquals("beta [KEY65]", cache.format(binding, "beta ", true, Locale.ROOT));
      assertEquals("beta [KEY66]", cache.format(binding.withCode(66), "beta ", true, Locale.ROOT));
      assertEquals("Toggle: key65", cache.format(binding, "Toggle", false, Locale.ROOT));
      assertEquals("Toggle: [KEY65]", cache.format(binding, "Toggle: ", true, Locale.ROOT));
      assertEquals("Toggle: [KEY65]", cache.format(binding, "Toggle: ", true, Locale.forLanguageTag("tr")));
      assertEquals(6, calls.get());
      assertEquals("Toggle: [KEY65]", cache.format(binding.withMouse(true), "Toggle: ", true, Locale.forLanguageTag("tr")));
      assertEquals(7, calls.get());
      assertEquals("Hold: key65", cache.format(binding.withMode(Keybind.Mode.HOLD), "Hold", false, Locale.ROOT));
      assertEquals(8, calls.get());
   }
}
