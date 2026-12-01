package dev.schizo.client.gui.components;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HoverScrollDelayTest {
   @Test void idleRowsDoNotReadClockAndHoverUsesExactDelay() {
      var clock = new AtomicLong();
      var reads = new AtomicLong();
      var delay = new HoverScrollDelay(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      for (int i = 0; i < 1000; i++) assertFalse(delay.ready(false));
      assertEquals(0L, reads.get());
      assertFalse(delay.ready(true));
      for (int i = 1; i <= 1000; i++) {
         clock.set(i * 1_000_000L);
         assertEquals(i >= 750, delay.ready(true));
      }
   }

   @Test void leavingAndResettingRequireFreshDwell() {
      var clock = new AtomicLong();
      var delay = new HoverScrollDelay(clock::get);
      assertFalse(delay.ready(true));
      clock.addAndGet(750_000_000L);
      assertTrue(delay.ready(true));
      assertFalse(delay.ready(false));
      assertFalse(delay.ready(true));
      clock.addAndGet(749_999_999L);
      assertFalse(delay.ready(true));
      clock.incrementAndGet();
      assertTrue(delay.ready(true));
      delay.reset();
      assertFalse(delay.ready(true));
   }

   @Test void clockWrapPreservesDwellAndBackwardMovementRestartsIt() {
      var clock = new AtomicLong(Long.MAX_VALUE - 100_000_000L);
      var delay = new HoverScrollDelay(clock::get);
      assertFalse(delay.ready(true));
      clock.addAndGet(750_000_000L);
      assertTrue(delay.ready(true));
      clock.addAndGet(-800_000_000L);
      assertFalse(delay.ready(true));
      clock.addAndGet(750_000_000L);
      assertTrue(delay.ready(true));
   }
}
