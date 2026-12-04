package dev.schizo.client.gui.screens;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScreenTransitionStateTest {
   private static final long DURATION = 180_000_000L;
   private final AtomicLong clock = new AtomicLong();
   private final AtomicLong revision = new AtomicLong();
   private final AtomicLong reads = new AtomicLong();
   private final ScreenTransitionTiming transition = new ScreenTransitionTiming(
      DURATION, () -> { reads.incrementAndGet(); return clock.get(); }, revision::get);

   @Test void closeDuringOpeningPreservesOpacityAndUsesOnlyRemainingDistance() {
      transition.open(false);
      clock.set(DURATION / 4);
      assertEquals(0.25F, transition.opacity(), 0.00001F);
      transition.close();
      assertEquals(0.25F, transition.opacity(), 0.00001F);
      clock.set(DURATION / 2 - 1);
      assertFalse(transition.complete());
      clock.incrementAndGet();
      assertTrue(transition.complete());
      assertEquals(0F, transition.opacity());
   }

   @Test void hiddenReducedMotionPulsePermanentlySettlesOpening() {
      transition.open(false);
      clock.set(DURATION / 4);
      revision.addAndGet(2L);
      assertEquals(1F, transition.opacity());
      clock.set(DURATION / 2);
      assertEquals(1F, transition.opacity());
      transition.close();
      assertEquals(1F, transition.opacity());
      clock.addAndGet(DURATION / 2);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
   }

   @Test void reducedMotionPulseDuringClosingCannotResumeFade() {
      transition.open(true);
      transition.close();
      clock.set(DURATION / 2);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
      revision.addAndGet(2L);
      assertTrue(transition.complete());
      assertEquals(0F, transition.opacity());
   }

   @Test void startsAndClosesImmediatelyWithReducedMotion() {
      revision.set(1L);
      transition.open(false);
      assertEquals(1F, transition.opacity());
      transition.close();
      assertTrue(transition.complete());
      assertEquals(0F, transition.opacity());
      assertEquals(0L, reads.get());
      revision.incrementAndGet();
      assertTrue(transition.complete());
      assertEquals(0F, transition.opacity());
   }

   @Test void invalidClockSampleDoesNotReverseEitherDirection() {
      transition.open(false);
      clock.set(DURATION / 2);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
      clock.set(DURATION / 4);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
      transition.close();
      assertEquals(0.5F, transition.opacity(), 0.00001F);
      clock.set(DURATION * 3 / 4);
      assertEquals(0.25F, transition.opacity(), 0.00001F);
      clock.set(DURATION / 2);
      assertEquals(0.25F, transition.opacity(), 0.00001F);
      clock.set(DURATION);
      assertTrue(transition.complete());
   }

   @Test void nanoTimeWraparoundAndRepeatedCloseKeepDeadline() {
      clock.set(Long.MAX_VALUE - DURATION / 2);
      transition.open(true);
      transition.close();
      clock.addAndGet(DURATION / 2);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
      transition.close();
      clock.addAndGet(DURATION / 2);
      assertTrue(transition.complete());
   }

   @Test void completedTransitionsStopReadingClockAndReopeningStartsFresh() {
      transition.open(false);
      clock.set(DURATION);
      assertEquals(1F, transition.opacity());
      long before = reads.get();
      for (int i = 0; i < 100; i++) assertEquals(1F, transition.opacity());
      assertEquals(before, reads.get());
      transition.close();
      clock.addAndGet(DURATION);
      assertTrue(transition.complete());
      before = reads.get();
      for (int i = 0; i < 100; i++) assertTrue(transition.complete());
      assertEquals(before, reads.get());
      transition.open(false);
      assertEquals(0F, transition.opacity());
      clock.addAndGet(DURATION / 2);
      assertEquals(0.5F, transition.opacity(), 0.00001F);
   }

   @Test void invalidDurationSettlesWithoutSamplingClock() {
      var invalid = new ScreenTransitionTiming(-1L,
         () -> { throw new AssertionError("invalid duration read clock"); }, revision::get);
      invalid.open(false);
      assertEquals(1F, invalid.opacity());
      invalid.close();
      assertTrue(invalid.complete());
      assertEquals(0F, invalid.opacity());
   }
}
