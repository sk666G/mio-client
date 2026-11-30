package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiscreteKeyLatchTest {
   @Test void heldDiscreteActionIsBlockedUntilRelease() {
      var latch = new DiscreteKeyLatch();
      assertFalse(latch.blocks(32));
      latch.hold(32);
      assertTrue(latch.blocks(32));
      assertFalse(latch.blocks(65));
      assertTrue(latch.release(32));
      assertFalse(latch.blocks(32));
      assertFalse(latch.release(32));
   }

   @Test void reconciliationRetainsOnlyStillHeldKeys() {
      var latch = new DiscreteKeyLatch();
      latch.hold(32);
      latch.hold(257);
      latch.hold(256);
      latch.reconcile(key -> key == 257);
      assertFalse(latch.blocks(32));
      assertTrue(latch.blocks(257));
      assertFalse(latch.blocks(256));
      latch.reconcile(key -> false);
      assertFalse(latch.blocks(257));
   }

   @Test void invalidKeyCannotAcquireLatch() {
      var latch = new DiscreteKeyLatch();
      latch.hold(-1);
      assertFalse(latch.blocks(-1));
      assertFalse(latch.release(-1));
   }
}
