package dev.schizo.client.render;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class TexturePublicationTest {
   @Test void successTransfersWithoutCallerDisposal() {
      Object replacement = new Object();
      var active = new AtomicReference<Object>();
      var closes = new AtomicInteger();
      TexturePublication.register(replacement, active::get, active::set, ignored -> closes.incrementAndGet());
      assertSame(replacement, active.get());
      assertEquals(0, closes.get());
   }

   @Test void failureBeforePublicationClosesOnlyReplacement() {
      Object previous = new Object(), replacement = new Object();
      var active = new AtomicReference<>(previous);
      var closes = new AtomicInteger();
      var failure = new IllegalStateException("before publication");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, active::get, ignored -> { throw failure; },
            texture -> { assertSame(replacement, texture); closes.incrementAndGet(); })));
      assertSame(previous, active.get());
      assertEquals(1, closes.get());
   }

   @Test void failureAfterPublicationNeverClosesManagerOwnedTexture() {
      Object replacement = new Object();
      var active = new AtomicReference<Object>();
      var failure = new AssertionError("predecessor retirement");
      assertSame(failure, assertThrows(AssertionError.class, () ->
         TexturePublication.register(replacement, active::get, texture -> {
            active.set(texture);
            throw failure;
         }, ignored -> fail("manager owns replacement"))));
      assertSame(replacement, active.get());
   }

   @Test void publishedTextureRetiresStagingDataExactlyOnceEvenWhenRegistrationThrows() {
      Object replacement = new Object();
      var active = new AtomicReference<Object>();
      var retirements = new AtomicInteger();
      TexturePublication.register(replacement, active::get, active::set,
         ignored -> fail("live texture"), texture -> {
            assertSame(replacement, texture);
            retirements.incrementAndGet();
         });
      assertEquals(1, retirements.get());
      var failure = new IllegalStateException("predecessor retirement");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, active::get, texture -> {
            active.set(texture);
            throw failure;
         }, ignored -> fail("live texture"), ignored -> retirements.incrementAndGet())));
      assertEquals(2, retirements.get());
      assertSame(replacement, active.get());
   }

   @Test void stagingCleanupFailurePreservesPublicationAndOriginalException() {
      Object replacement = new Object();
      var active = new AtomicReference<Object>();
      var registration = new IllegalStateException("registration");
      var cleanup = new IllegalStateException("staging cleanup");
      var calls = new AtomicInteger();
      assertSame(registration, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, active::get, texture -> {
            active.set(texture);
            throw registration;
         }, ignored -> fail("live texture"), ignored -> {
            calls.incrementAndGet();
            throw cleanup;
         })));
      assertArrayEquals(new Throwable[]{cleanup}, registration.getSuppressed());
      assertSame(cleanup, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, active::get, active::set,
            ignored -> fail("live texture"), ignored -> {
               calls.incrementAndGet();
               throw cleanup;
            })));
      assertEquals(2, calls.get());
      assertSame(replacement, active.get());
   }

   @Test void unpublishedOrUnknownOwnershipNeverInvokesPublishedCleanup() {
      Object replacement = new Object();
      var failure = new IllegalStateException("registration");
      var closes = new AtomicInteger();
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, () -> null, ignored -> { throw failure; },
            ignored -> closes.incrementAndGet(), ignored -> fail("not published"))));
      assertEquals(1, closes.get());
      var unknown = new IllegalStateException("unknown ownership");
      assertSame(unknown, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, () -> { throw failure; }, ignored -> { throw unknown; },
            ignored -> fail("unknown ownership"), ignored -> fail("unknown ownership"))));
      assertArrayEquals(new Throwable[]{failure}, unknown.getSuppressed());
   }

   @Test void cleanupFailureIsSuppressedAndLookupFailureDoesNotDispose() {
      Object replacement = new Object();
      var failure = new IllegalStateException("registration");
      var cleanup = new IllegalStateException("cleanup");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, () -> null, ignored -> { throw failure; },
            ignored -> { throw cleanup; })));
      assertArrayEquals(new Throwable[]{cleanup}, failure.getSuppressed());
      var second = new IllegalStateException("registration");
      assertSame(second, assertThrows(IllegalStateException.class, () ->
         TexturePublication.register(replacement, () -> { throw cleanup; }, ignored -> { throw second; },
            ignored -> fail("unknown ownership"))));
      assertArrayEquals(new Throwable[]{cleanup}, second.getSuppressed());
   }
}
