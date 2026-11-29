package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RenderFailureCleanupTest {
   @Test
   void attemptsEveryActionAndPreservesPrimaryFailure() {
      RuntimeException primary = new RuntimeException("draw");
      RuntimeException first = new RuntimeException("quad");
      AssertionError second = new AssertionError("line");
      List<String> calls = new ArrayList<>();
      RenderFailureCleanup.suppress(primary,
         () -> { calls.add("quad"); throw first; },
         () -> { calls.add("line"); throw second; },
         () -> { calls.add("font"); throw primary; },
         () -> calls.add("restore"));
      assertEquals(List.of("quad", "line", "font", "restore"), calls);
      assertArrayEquals(new Throwable[]{first, second}, primary.getSuppressed());
   }

   @Test
   void failedGlyphBeginDiscardsPartialStateAndAllowsRetry() {
      GlyphBatchOwner<Object> owner = new GlyphBatchOwner<>();
      Object atlas = new Object();
      List<String> calls = new ArrayList<>();
      RuntimeException primary = new RuntimeException("begin");
      RuntimeException cleanup = new RuntimeException("discard");
      assertSame(primary, assertThrows(RuntimeException.class, () ->
         owner.begin(atlas, value -> true,
            () -> { calls.add("partial begin"); throw primary; },
            () -> { calls.add("discard"); throw cleanup; })));
      assertArrayEquals(new Throwable[]{cleanup}, primary.getSuppressed());
      owner.begin(atlas, value -> true, () -> calls.add("retry"), () -> calls.add("unexpected discard"));
      owner.flush(value -> true, () -> calls.add("submit"), () -> calls.add("unexpected discard"));
      assertEquals(List.of("partial begin", "discard", "retry", "submit"), calls);
   }
}
