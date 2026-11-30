package dev.schizo.client.modules.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PaletteTransactionTest {
   @Test void successfulStepsCommitInOrder() {
      var order = new ArrayList<String>();
      PaletteTransaction.apply(List.of(
         new PaletteTransaction.Step(() -> order.add("a"), () -> fail("unexpected rollback")),
         new PaletteTransaction.Step(() -> order.add("b"), () -> fail("unexpected rollback"))));
      assertEquals(List.of("a", "b"), order);
   }

   @Test void failedStepAndEarlierStepsRollbackInReverseOrder() {
      var order = new ArrayList<String>();
      var first = new AtomicInteger(1);
      var second = new AtomicInteger(2);
      var failure = new IllegalStateException("callback failed");
      var thrown = assertThrows(IllegalStateException.class, () -> PaletteTransaction.apply(List.of(
         new PaletteTransaction.Step(() -> first.set(10), () -> { first.set(1); order.add("first"); }),
         new PaletteTransaction.Step(() -> { second.set(20); throw failure; },
            () -> { second.set(2); order.add("second"); }),
         new PaletteTransaction.Step(() -> fail("unattempted step"), () -> fail("unattempted rollback")))));
      assertSame(failure, thrown);
      assertEquals(1, first.get());
      assertEquals(2, second.get());
      assertEquals(List.of("second", "first"), order);
   }

   @Test void rollbackFailureDoesNotPreventEarlierRestoration() {
      var original = new AssertionError("apply failed");
      var cleanup = new IllegalStateException("rollback failed");
      var restored = new AtomicInteger();
      var thrown = assertThrows(AssertionError.class, () -> PaletteTransaction.apply(List.of(
         new PaletteTransaction.Step(() -> {}, restored::incrementAndGet),
         new PaletteTransaction.Step(() -> {}, () -> { throw original; }),
         new PaletteTransaction.Step(() -> { throw original; }, () -> { throw cleanup; }))));
      assertSame(original, thrown);
      assertArrayEquals(new Throwable[]{cleanup}, thrown.getSuppressed());
      assertEquals(1, restored.get());
   }
}
