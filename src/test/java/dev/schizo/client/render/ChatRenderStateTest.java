package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatRenderStateTest {
   @Test void nestedScopesRestoreThePreviousCollectorSelection() {
      boolean previous = FontActiveTextCollector.customChatTextEnabled;
      try {
         FontActiveTextCollector.customChatTextEnabled = false;
         FontActiveTextCollector.withChatRenderState(true, () -> {
            assertTrue(FontActiveTextCollector.customChatTextEnabled);
            FontActiveTextCollector.withChatRenderState(false,
               () -> assertFalse(FontActiveTextCollector.customChatTextEnabled),
               () -> fail("Successful nested render discarded"));
            assertTrue(FontActiveTextCollector.customChatTextEnabled);
         }, () -> fail("Successful render discarded"));
         assertFalse(FontActiveTextCollector.customChatTextEnabled);
      } finally {
         FontActiveTextCollector.customChatTextEnabled = previous;
      }
   }

   @Test void failureRestoresSelectionAndPreservesOriginalError() {
      boolean previous = FontActiveTextCollector.customChatTextEnabled;
      try {
         FontActiveTextCollector.customChatTextEnabled = false;
         var original = new IllegalStateException("render failed");
         var cleanup = new AssertionError("discard failed");
         assertSame(original, assertThrows(IllegalStateException.class, () ->
            FontActiveTextCollector.withChatRenderState(true, () -> { throw original; },
               () -> { throw cleanup; })));
         assertArrayEquals(new Throwable[]{cleanup}, original.getSuppressed());
         assertFalse(FontActiveTextCollector.customChatTextEnabled);
      } finally {
         FontActiveTextCollector.customChatTextEnabled = previous;
      }
   }
}
