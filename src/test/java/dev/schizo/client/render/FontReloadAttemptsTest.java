package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static dev.schizo.client.render.FontReloadAttempts.Result.*;

class FontReloadAttemptsTest {
   @Test void failedRequestIsReportedOnceUntilExplicitRetryOrNewConfiguration() {
      var attempts = new FontReloadAttempts<String>();
      var calls = new AtomicInteger();
      var failures = new ArrayList<RuntimeException>();
      var failure = new IllegalStateException("injected");
      Runnable install = () -> { calls.incrementAndGet(); throw failure; };
      assertEquals(FAILED, attempts.process("A", true, false, () -> false, false, install, failures::add));
      for (int i = 0; i < 100; i++) {
         assertEquals(SKIPPED, attempts.process("A", false, false, () -> false, false, install, failures::add));
      }
      assertEquals(1, calls.get());
      assertEquals(java.util.List.of(failure), failures);
      assertEquals(FAILED, attempts.process("A", true, false, () -> false, false, install, failures::add));
      assertEquals(FAILED, attempts.process("B", false, false, () -> false, false, install, failures::add));
      assertEquals(3, calls.get());
   }

   @Test void pendingGeometryDefersWithoutConsumingAnAttempt() {
      var attempts = new FontReloadAttempts<String>();
      var calls = new AtomicInteger();
      assertEquals(DEFERRED, attempts.process("A", true, false, () -> false, true, calls::incrementAndGet, e -> fail(e)));
      assertEquals(0, calls.get());
      assertEquals(READY, attempts.process("A", true, false, () -> false, false, calls::incrementAndGet, e -> fail(e)));
      assertEquals(1, calls.get());
   }

   @Test void activePublicationAfterFailureDoesNotBlockLaterInvalidation() {
      var attempts = new FontReloadAttempts<String>();
      var active = new java.util.concurrent.atomic.AtomicBoolean();
      assertEquals(FAILED, attempts.process("A", true, false, active::get, false, () -> {
         active.set(true);
         throw new IllegalStateException("retirement failure");
      }, e -> {}));
      // No intervening tick while the successfully published atlas was active.
      active.set(false);
      assertEquals(READY, attempts.process("A", false, false, active::get, false, () -> active.set(true), e -> fail(e)));
   }

   @Test void inspectionFailureIsSuppressedOnTheOriginalFailure() {
      var attempts = new FontReloadAttempts<String>();
      var inspections = new AtomicInteger();
      var failure = new IllegalStateException("install");
      var inspection = new IllegalStateException("inspect");
      assertEquals(FAILED, attempts.process("A", true, false, () -> {
         if (inspections.incrementAndGet() == 1) return false;
         throw inspection;
      }, false, () -> { throw failure; }, reported -> {
         assertSame(failure, reported);
         assertArrayEquals(new Throwable[]{inspection}, reported.getSuppressed());
      }));
   }

   @Test void successfulNewRequestClearsOldFailure() {
      var attempts = new FontReloadAttempts<String>();
      assertEquals(FAILED, attempts.process("A", true, false, () -> false, false,
         () -> { throw new IllegalStateException(); }, e -> {}));
      assertEquals(READY, attempts.process("B", true, false, () -> false, false, () -> {}, e -> fail(e)));
      assertEquals(READY, attempts.process("A", false, false, () -> false, false, () -> {}, e -> fail(e)));
   }

   @Test void fatalErrorsAreNotConvertedToRecoverableFailures() {
      var attempts = new FontReloadAttempts<String>();
      var fatal = new AssertionError("injected fatal error");
      assertSame(fatal, assertThrows(AssertionError.class, () ->
         attempts.process("A", true, false, () -> false, false, () -> { throw fatal; }, e -> fail(e))));
   }
   @Test void lossOfFallbackAllowsOneRecoveryAttemptForSameFailedConfiguration() {
      var attempts = new FontReloadAttempts<String>();
      var calls = new AtomicInteger();
      Runnable install = () -> { calls.incrementAndGet(); throw new IllegalStateException(); };
      assertEquals(FAILED, attempts.process("A", true, true, () -> false, false, install, e -> {}));
      assertEquals(SKIPPED, attempts.process("A", false, true, () -> false, false, install, e -> fail(e)));
      assertEquals(FAILED, attempts.process("A", false, false, () -> false, false, install, e -> {}));
      for (int i = 0; i < 100; i++) {
         assertEquals(SKIPPED, attempts.process("A", false, false, () -> false, false, install, e -> fail(e)));
      }
      assertEquals(2, calls.get());
   }

   @Test void pendingGeometryDoesNotConsumeFallbackLossRecovery() {
      var attempts = new FontReloadAttempts<String>();
      var calls = new AtomicInteger();
      assertEquals(FAILED, attempts.process("A", true, true, () -> false, false,
         () -> { throw new IllegalStateException(); }, e -> {}));
      assertEquals(DEFERRED, attempts.process("A", false, false, () -> false, true, calls::incrementAndGet, e -> fail(e)));
      assertEquals(READY, attempts.process("A", false, false, () -> false, false, calls::incrementAndGet, e -> fail(e)));
      assertEquals(1, calls.get());
   }
}
