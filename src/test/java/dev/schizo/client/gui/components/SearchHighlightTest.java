package dev.schizo.client.gui.components;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SearchHighlightTest {
   @Test void threePulsesUseElapsedTimeAndStopAfterNineHundredMilliseconds() {
      var clock = new AtomicLong();
      var reads = new AtomicLong();
      var highlight = new SearchHighlight(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      assertEquals(0F, highlight.sample(false));
      assertEquals(0L, reads.get());
      highlight.start();
      for (int i = 0; i < 900; i++) {
         clock.set(i * 1_000_000L);
         int phase = i % 300;
         assertEquals(Math.min(phase, 300 - phase) / 150F, highlight.sample(false), 0.000001F);
      }
      clock.set(900_000_000L);
      assertEquals(0F, highlight.sample(false));
      long before = reads.get();
      assertEquals(0F, highlight.sample(false));
      assertEquals(before, reads.get());
   }

   @Test void reducedMotionIsSteadyAndHiddenHighlightsDoNotReplay() {
      var clock = new AtomicLong();
      var highlight = new SearchHighlight(clock::get);
      highlight.start();
      for (int i = 0; i < 900; i++) {
         clock.set(i * 1_000_000L);
         assertEquals(1F, highlight.sample(true));
      }
      clock.set(900_000_000L);
      assertEquals(0F, highlight.sample(true));
      highlight.start();
      clock.addAndGet(5_000_000_000L);
      assertEquals(0F, highlight.sample(false));
   }

   @Test void retriggerAndClockWrapPreserveMonotonicTiming() {
      var clock = new AtomicLong();
      var highlight = new SearchHighlight(clock::get);
      highlight.start();
      clock.addAndGet(75_000_000L);
      assertEquals(0.5F, highlight.sample(false));
      highlight.start();
      assertEquals(0F, highlight.sample(false));
      clock.set(Long.MAX_VALUE - 50_000_000L);
      highlight.start();
      clock.addAndGet(150_000_000L);
      assertEquals(1F, highlight.sample(false));
      clock.addAndGet(-200_000_000L);
      assertEquals(0F, highlight.sample(false));
   }
}
