package dev.schizo.client.gui.screens;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EditorInputRoutingTest {
   @Test void noOwnerLeavesEventForNormalNavigation() {
      assertFalse(EditorInputRouting.<Object>consume(null,
         ignored -> { throw new AssertionError("Unexpected validation"); },
         ignored -> { throw new AssertionError("Unexpected dispatch"); }));
   }

   @Test void invalidatedOwnerConsumesEventWithoutDispatch() {
      Object owner = new Object();
      var cancelled = new AtomicInteger();
      var shortcuts = new AtomicInteger();
      boolean consumed = EditorInputRouting.consume(owner, editor -> {
         assertSame(owner, editor);
         cancelled.incrementAndGet();
         return null;
      }, ignored -> fail("Cancelled editor received input"));
      if (!consumed) shortcuts.incrementAndGet();
      assertTrue(consumed);
      assertEquals(1, cancelled.get());
      assertEquals(0, shortcuts.get());
   }

   @Test void validOwnerReceivesExactlyOneEvent() {
      Object owner = new Object();
      var delivered = new AtomicInteger();
      assertTrue(EditorInputRouting.consume(owner, editor -> editor, editor -> {
         assertSame(owner, editor);
         delivered.incrementAndGet();
      }));
      assertEquals(1, delivered.get());
   }

   @Test void dispatchFailureCannotBecomeAnUnhandledShortcut() {
      Object owner = new Object();
      var failure = new IllegalStateException("editor failure");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         EditorInputRouting.consume(owner, editor -> editor, editor -> { throw failure; })));
   }
}
