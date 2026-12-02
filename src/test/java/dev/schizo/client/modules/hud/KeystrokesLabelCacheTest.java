package dev.schizo.client.modules.hud;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class KeystrokesLabelCacheTest {
   @Test void stableLabelsTranslateOncePerRefreshInterval() {
      var calls = new AtomicInteger();
      var cache = new KeystrokesLabelCache<Object>(b -> { calls.incrementAndGet(); return "space"; }, "SPACE");
      Object binding = new Object(), language = new Object(), key = new Object();
      assertEquals("SPACE", cache.resolve(binding, key, language, 0));
      for (int frame = 1; frame < 1000; frame++) {
         assertEquals("SPACE", cache.resolve(binding, key, language, frame * 1_000_000L));
      }
      assertEquals(1, calls.get());
      assertEquals("SPACE", cache.resolve(binding, key, language, KeystrokesLabelCache.REFRESH_NANOS));
      assertEquals(2, calls.get());
   }

   @Test void rebindLanguageAndKeyboardLayoutChangesRefreshLabels() {
      var text = new AtomicReference<>("w");
      var cache = new KeystrokesLabelCache<Object>(b -> text.get(), "W");
      Object binding = new Object(), language = new Object();
      assertEquals("W", cache.resolve(binding, "w", language, 0));
      text.set("z");
      assertEquals("Z", cache.resolve(binding, "z", language, 1));
      text.set("up");
      language = new Object();
      assertEquals("UP", cache.resolve(binding, "z", language, 2));
      text.set("arrow");
      assertEquals("UP", cache.resolve(binding, "z", language, 3));
      assertEquals("ARROW", cache.resolve(binding, "z", language, 2 + KeystrokesLabelCache.REFRESH_NANOS));
      text.set("  ");
      assertEquals("W", cache.resolve(new Object(), "z", language, 3 + KeystrokesLabelCache.REFRESH_NANOS));
   }
}
