package dev.schizo.client.utils;

import dev.schizo.client.gui.UiMotionPolicy;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimationInterruptionTest {
   private static final long MS = 1_000_000L;
   private boolean oldMotion;

   @BeforeEach void normalMotion() {
      oldMotion = UiMotionPolicy.isReducedMotion();
      UiMotionPolicy.setReducedMotion(false);
   }

   @AfterEach void restoreMotion() {
      UiMotionPolicy.setReducedMotion(oldMotion);
   }

   @Test void backwardsClockDoesNotRewindOrAccelerateARetarget() {
      AtomicLong clock = new AtomicLong();
      var a = new FloatAnimation(clock::get);
      a.setTarget(100F, 1000L);
      clock.set(500 * MS);
      assertEquals(50F, a.getValue());
      clock.set(300 * MS);
      assertEquals(50F, a.getValue());
      a.setTarget(0F, 500L);
      assertEquals(50F, a.getValue());
      clock.set(500 * MS);
      assertEquals(50F, a.getValue());
      clock.set(750 * MS);
      assertEquals(25F, a.getValue());
      clock.set(1000 * MS);
      assertEquals(0F, a.getValue());
   }

   @Test void reducedMotionPulseSettlesHiddenSegmentsAndGuardedTargets() {
      AtomicLong clock = new AtomicLong();
      var a = new FloatAnimation(clock::get);
      var b = new FloatAnimation(clock::get);
      a.setTarget(1F, 1000L);
      b.setTarget(1F, 1000L);
      clock.set(200 * MS);
      UiMotionPolicy.setReducedMotion(true);
      UiMotionPolicy.setReducedMotion(false);
      assertEquals(1F, a.getValue());
      assertTrue(b.needsTimedTarget(1F));
      b.setTarget(1F, 1000L);
      assertEquals(1F, b.getValue());
      assertFalse(b.needsTimedTarget(1F));
   }

   @Test void reducedMotionPulseRetargetStartsFromSettledOldTarget() {
      AtomicLong clock = new AtomicLong();
      var a = new FloatAnimation(clock::get);
      a.setTarget(100F, 1000L);
      clock.set(200 * MS);
      UiMotionPolicy.setReducedMotion(true);
      UiMotionPolicy.setReducedMotion(false);
      a.setTarget(0F, 500L);
      assertEquals(100F, a.getValue());
      clock.set(450 * MS);
      assertEquals(50F, a.getValue());
   }

   @Test void repeatedPolicyWritesDoNotInvalidateActiveMotion() {
      AtomicLong clock = new AtomicLong();
      var a = new FloatAnimation(clock::get);
      a.setTarget(1F, 1000L);
      clock.set(500 * MS);
      UiMotionPolicy.setReducedMotion(false);
      assertFalse(a.needsTimedTarget(1F));
      assertEquals(0.5F, a.getValue());
   }

   @Test void changingCurvePreservesCurrentValueAndDeadline() {
      AtomicLong clock = new AtomicLong();
      var a = new InterpolatedFloat(() -> 1F, true, 1000L, new FloatAnimation(clock::get));
      a.setTarget(100F);
      clock.set(500 * MS);
      a.setEasingEnabled(false);
      assertEquals(87.5F, a.getValue());
      assertEquals(87.5F, a.updateAndGet());
      clock.set(750 * MS);
      assertEquals(93.75F, a.updateAndGet());
      a.setEasingEnabled(true);
      assertEquals(93.75F, a.updateAndGet());
      clock.set(1000 * MS);
      assertEquals(100F, a.updateAndGet());
   }

   @Test void timedRetargetSynchronizesCachedValueEvenWithoutRendering() {
      AtomicLong clock = new AtomicLong();
      var a = new InterpolatedFloat(() -> 1F, false, 1000L, new FloatAnimation(clock::get));
      a.setTarget(100F);
      clock.set(400 * MS);
      a.setTarget(0F);
      assertEquals(40F, a.getValue());
      assertEquals(a.previousValue, a.getValue());
      assertEquals(40F, a.updateAndGet());
   }

   @Test void sameTimestampAcrossFrameSchedulesAndReversals() {
      for (int step : new int[]{4, 16, 33, 100, 250}) {
         AtomicLong clock = new AtomicLong();
         var frequent = new FloatAnimation(clock::get);
         var sparse = new FloatAnimation(clock::get);
         FloatAnimation.Curve easing = UiMotionPolicy::scrollProgress;
         frequent.setTarget(100F, 1000L);
         sparse.setTarget(100F, 1000L);
         frequent.getValue(easing);
         sparse.getValue(easing);
         for (int t = step; t < 500; t += step) {
            clock.set(t * MS);
            frequent.getValue(easing);
         }
         clock.set(500 * MS);
         assertEquals(sparse.getValue(easing), frequent.getValue(easing));
         frequent.setTarget(0F, 500L);
         sparse.setTarget(0F, 500L);
         for (int t = 500 + step; t < 750; t += step) {
            clock.set(t * MS);
            frequent.getValue(easing);
         }
         clock.set(750 * MS);
         assertEquals(sparse.getValue(easing), frequent.getValue(easing));
         clock.set(1000 * MS);
         assertEquals(sparse.getValue(easing), frequent.getValue(easing));
         assertEquals(0F, frequent.getValue(easing));
      }
   }
}
