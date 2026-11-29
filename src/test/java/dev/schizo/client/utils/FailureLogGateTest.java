package dev.schizo.client.utils;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FailureLogGateTest {
   @Test
   void suppressesRepeatedFailuresUntilIntervalElapses() {
      FailureLogGate gate = new FailureLogGate(100L);

      FailureLogGate.Decision first = gate.acquire(1_000L);
      assertTrue(first.shouldLog());
      assertEquals(0L, first.suppressedSinceLastLog());

      assertFalse(gate.acquire(1_050L).shouldLog());
      assertFalse(gate.acquire(1_099L).shouldLog());

      FailureLogGate.Decision next = gate.acquire(1_100L);
      assertTrue(next.shouldLog());
      assertEquals(2L, next.suppressedSinceLastLog());
   }

   @Test
   void requiresPositiveInterval() {
      assertThrows(IllegalArgumentException.class, () -> new FailureLogGate(0L));
   }
   @Test
   void firstNegativeNanoTimeIsNotSuppressed() {
      FailureLogGate gate = new FailureLogGate(100L);
      assertTrue(gate.acquire(-1_000L).shouldLog());
      assertFalse(gate.acquire(-950L).shouldLog());
      assertEquals(new FailureLogGate.Decision(true, 1L), gate.acquire(-900L));
   }

   @Test
   void elapsedTimeWorksAcrossSignedLongWrap() {
      FailureLogGate gate = new FailureLogGate(10L);
      assertTrue(gate.acquire(Long.MAX_VALUE - 4L).shouldLog());
      assertFalse(gate.acquire(Long.MIN_VALUE + 3L).shouldLog());
      assertEquals(new FailureLogGate.Decision(true, 1L), gate.acquire(Long.MIN_VALUE + 5L));
   }

   @Test
   void concurrentFailuresAreCountedWithoutDroppingSuppressedEvents() throws Exception {
      FailureLogGate gate = new FailureLogGate(100L);
      assertTrue(gate.acquire(0L).shouldLog());
      var start = new java.util.concurrent.CountDownLatch(1);
      try (var executor = java.util.concurrent.Executors.newFixedThreadPool(4)) {
         var workers = new java.util.ArrayList<java.util.concurrent.Future<?>>();
         for (int worker = 0; worker < 4; worker++) {
            workers.add(executor.submit(() -> {
               start.await();
               for (int i = 0; i < 250; i++) assertFalse(gate.acquire(50L).shouldLog());
               return null;
            }));
         }
         start.countDown();
         for (var worker : workers) worker.get(5L, java.util.concurrent.TimeUnit.SECONDS);
      }
      assertEquals(new FailureLogGate.Decision(true, 1_000L), gate.acquire(100L));
   }
}
