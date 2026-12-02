package dev.schizo.client.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class FloatAnimationTest {
   private static final long MILLIS = 1_000_000L;

   @Test
   void floatingScrollRespondsAndSettlesWithoutOvershoot() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      FloatAnimation.Curve curve = dev.schizo.client.gui.UiMotionPolicy::scrollProgress;
      animation.setTarget(-100F, 140L);
      clock.set(70L * MILLIS);
      assertEquals(-75F, animation.getValue(curve), 0.00001F);
      animation.setTarget(-20F, 140L);
      assertEquals(-75F, animation.getValue(curve), 0.00001F);
      float previous = -75F;
      for (int step = 1; step <= 140; step++) {
         clock.set((70L + step) * MILLIS);
         float value = animation.getValue(curve);
         org.junit.jupiter.api.Assertions.assertTrue(value >= previous && value <= -20F);
         previous = value;
      }
      assertEquals(-20F, animation.getValue(curve));
   }

   @Test
   void continuousTargetGuardPreservesAnimationAndReducedMotion() {
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         AtomicLong clock = new AtomicLong();
         FloatAnimation animation = new FloatAnimation(clock::get);
         org.junit.jupiter.api.Assertions.assertTrue(animation.needsTimedTarget(-100F));
         animation.setTarget(-100F, 140L);
         clock.set(70L * MILLIS);
         org.junit.jupiter.api.Assertions.assertFalse(animation.needsTimedTarget(-100F));
         assertEquals(-50F, animation.getValue(), 0.00001F);
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(true);
         org.junit.jupiter.api.Assertions.assertTrue(animation.needsTimedTarget(-100F));
         animation.setTarget(-100F, 140L);
         assertEquals(-100F, animation.getValue());
         org.junit.jupiter.api.Assertions.assertFalse(animation.needsTimedTarget(-100F));
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void interpolatesUsingTheMonotonicClock() {
      AtomicLong clock = new AtomicLong(1_000_000_000L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 1_000L);
      assertEquals(0.0F, animation.getValue(), 0.000001F);

      clock.addAndGet(500L * MILLIS);
      assertEquals(0.5F, animation.getValue(), 0.000001F);

      clock.addAndGet(500L * MILLIS);
      assertEquals(1.0F, animation.getValue(), 0.000001F);
   }

   @Test
   void retargetsFromTheCurrentInterpolatedValue() {
      AtomicLong clock = new AtomicLong(0L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 1_000L);
      clock.addAndGet(500L * MILLIS);
      animation.setTarget(0.0F, 500L);

      assertEquals(0.5F, animation.getValue(), 0.000001F);
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.25F, animation.getValue(), 0.000001F);
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.0F, animation.getValue(), 0.000001F);
   }

   @Test
   void appliesEasingToMonotonicProgress() {
      AtomicLong clock = new AtomicLong(0L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 1_000L);
      clock.addAndGet(500L * MILLIS);

      assertEquals(0.25F, animation.getValue(value -> {
         float progress = (Float)value;
         return progress * progress;
      }), 0.000001F);
   }

   @Test
   void zeroAndNegativeDurationsCompleteImmediately() {
      AtomicLong clock = new AtomicLong(100L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 0L);
      assertEquals(1.0F, animation.getValue(), 0.000001F);

      animation.setTarget(0.0F, -500L);
      assertEquals(0.0F, animation.getValue(), 0.000001F);
   }

   @Test
   void elapsedTimeSurvivesSignedLongWraparound() {
      AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 50L * MILLIS);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 100L);
      clock.addAndGet(50L * MILLIS);
      assertEquals(0.5F, animation.getValue(), 0.000001F);

      clock.addAndGet(50L * MILLIS);
      assertEquals(1.0F, animation.getValue(), 0.000001F);
   }

   @Test
   void setValueSnapsEvenWhenTheRequestedValueIsAlreadyTheActiveTarget() {
      AtomicLong clock = new AtomicLong(0L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setValue(1.0F);
      animation.setTarget(0.0F, 1_000L);
      clock.addAndGet(500L * MILLIS);
      assertEquals(0.5F, animation.getValue(), 0.000001F);

      animation.setValue(0.0F);
      assertEquals(0.0F, animation.getValue(), 0.000001F);

      clock.addAndGet(500L * MILLIS);
      assertEquals(0.0F, animation.getValue(), 0.000001F);
   }

   @Test
   void setValueCanRestartAnAnimationFromAnExactBaseline() {
      AtomicLong clock = new AtomicLong(0L);
      FloatAnimation animation = new FloatAnimation(clock::get);

      animation.setTarget(1.0F, 1_000L);
      clock.addAndGet(600L * MILLIS);
      assertEquals(0.6F, animation.getValue(), 0.000001F);

      animation.setValue(0.0F);
      animation.setTarget(1.0F, 200L);
      assertEquals(0.0F, animation.getValue(), 0.000001F);

      clock.addAndGet(100L * MILLIS);
      assertEquals(0.5F, animation.getValue(), 0.000001F);
   }

   @Test
   void completedAnimationReturnsExactTargetWithoutFurtherClockReads() {
      AtomicLong clock=new AtomicLong();
      AtomicLong reads=new AtomicLong();
      FloatAnimation animation=new FloatAnimation(()->{reads.incrementAndGet();return clock.get();});
      animation.setValue(1.0e20F);
      animation.setTarget(1.0F,100L);
      clock.set(100L*MILLIS);
      assertEquals(1.0F,animation.getValue());
      long settledReads=reads.get();
      for(int i=0;i<100;i++) assertEquals(1.0F,animation.getValue());
      assertEquals(1.0F,animation.getValue(value->{throw new AssertionError("settled easing invoked");}));
      assertEquals(settledReads,reads.get());
   }

   @Test
   void reducedMotionReadFinishesInFlightAnimationWithoutRestartingIt() {
      boolean previous=dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         AtomicLong clock=new AtomicLong();
         FloatAnimation animation=new FloatAnimation(clock::get);
         animation.setTarget(1.0F,1000L);
         clock.set(250L*MILLIS);
         assertEquals(0.25F,animation.getValue(),0.000001F);
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(true);
         assertEquals(1.0F,animation.getValue());
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         assertEquals(1.0F,animation.getValue());
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void guardedTimedBooleanTargetsMatchUnconditionalUpdates() {
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         AtomicLong clock = new AtomicLong();
         FloatAnimation reference = new FloatAnimation(clock::get);
         FloatAnimation guarded = new FloatAnimation(clock::get);
         int requests = 0;
         for (int frame = 0; frame < 1000; frame++) {
            boolean target = frame / 47 % 2 == 0;
            dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(frame >= 200 && frame < 270);
            long duration = frame < 500 ? 65L : 130L;
            reference.setTarget(target, duration);
            if (guarded.needsTimedTarget(target)) {
               guarded.setTarget(target, duration);
               requests++;
            }
            assertEquals(reference.getValue(), guarded.getValue(), 0F);
            clock.addAndGet(4L * MILLIS);
         }
         org.junit.jupiter.api.Assertions.assertTrue(requests < 30);
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void guardedTargetStillSettlesReducedMotionWithoutSampling() {
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         AtomicLong clock = new AtomicLong();
         FloatAnimation animation = new FloatAnimation(clock::get);
         animation.setTarget(true, 1000L);
         clock.set(200L * MILLIS);
         org.junit.jupiter.api.Assertions.assertFalse(animation.needsTimedTarget(true));
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(true);
         org.junit.jupiter.api.Assertions.assertTrue(animation.needsTimedTarget(true));
         animation.setTarget(true, 1000L);
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         assertEquals(1F, animation.getValue());
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void identicalTargetsDoNotRestartActiveAnimation() {
      AtomicLong clock=new AtomicLong();
      FloatAnimation animation=new FloatAnimation(clock::get);
      animation.setTarget(1.0F,1000L);
      clock.set(400L*MILLIS);
      animation.setTarget(1.0F,1000L);
      clock.set(600L*MILLIS);
      assertEquals(0.6F,animation.getValue(),0.000001F);
   }
   @Test
   void immediateUpdateSettlesAnExistingTargetWithoutReadingTheClock() {
      AtomicLong clock = new AtomicLong();
      AtomicLong reads = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      animation.setTarget(1.0F, 1000L);
      clock.set(250L * MILLIS);
      assertEquals(0.25F, animation.getValue(), 0.000001F);
      long before = reads.get();

      animation.setTarget(1.0F, 0L);
      assertEquals(1.0F, animation.getValue());
      assertEquals(before, reads.get());

      animation.setTarget(false, 1000L);
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.75F, animation.getValue(), 0.000001F);
      before = reads.get();
      animation.setTarget(false, -1L);
      assertEquals(0.0F, animation.getValue());
      assertEquals(before, reads.get());
   }

   @Test
   void easedReversalStartsFromTheDisplayedCurve() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      java.util.function.Function<Float, Float> square = p -> p * p;

      animation.setTarget(1.0F, 1000L);
      clock.set(500L * MILLIS);
      assertEquals(0.25F, animation.getValue(square), 0.000001F);
      animation.setTarget(0.0F, 500L);
      assertEquals(0.25F, animation.getValue(square), 0.000001F);
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.1875F, animation.getValue(square), 0.000001F);
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.0F, animation.getValue(square));
   }

   @Test
   void cubicSelectionRetargetUsesTheCurveAtTheRetargetInstant() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      java.util.function.Function<Float, Float> cubic = p -> {
         float inverse = 1.0F - p;
         return 1.0F - inverse * inverse * inverse;
      };
      animation.setValue(10.0F);
      animation.setTarget(90.0F, 180L);
      clock.set(45L * MILLIS);
      animation.getValue(cubic);
      clock.set(90L * MILLIS);
      animation.setTarget(30.0F, 180L);
      assertEquals(80.0F, animation.getValue(cubic), 0.000001F);
      clock.addAndGet(180L * MILLIS);
      assertEquals(30.0F, animation.getValue(cubic));
   }

   @Test
   void linearSamplingRestoresLinearRetargeting() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setTarget(1.0F, 1000L);
      clock.set(500L * MILLIS);
      animation.getValue(p -> (Float)p * (Float)p);
      assertEquals(0.5F, animation.getValue(), 0.000001F);
      animation.setTarget(0.0F, 1000L);
      assertEquals(0.5F, animation.getValue(), 0.000001F);
   }

   @Test
   void overshootingCurvePreservesItsRetargetOrigin() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      java.util.function.Function<Float, Float> overshoot = p -> p + 3.0F * p * (1.0F - p);
      animation.setTarget(1.0F, 1000L);
      clock.set(500L * MILLIS);
      assertEquals(1.25F, animation.getValue(overshoot), 0.000001F);
      animation.setTarget(0.0F, 500L);
      assertEquals(1.25F, animation.getValue(overshoot), 0.000001F);
   }

   @Test
   void oppositeExtremeFiniteEndpointsNeverOverflow() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setValue(-Float.MAX_VALUE);
      animation.setTarget(Float.MAX_VALUE, 1000L);
      assertEquals(-Float.MAX_VALUE, animation.getValue());
      clock.set(500L * MILLIS);
      assertEquals(0.0F, animation.getValue());
      clock.set(1000L * MILLIS);
      assertEquals(Float.MAX_VALUE, animation.getValue());
   }

   @Test
   void invalidTargetsAreRejectedBeforeMutatingTheAnimation() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setTarget(1.0F, 1000L);
      clock.set(250L * MILLIS);
      for (float value : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
         org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> animation.setValue(value));
         org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> animation.setTarget(value, 0L));
      }
      assertEquals(0.25F, animation.getValue(), 0.000001F);
      clock.set(1000L * MILLIS);
      assertEquals(1.0F, animation.getValue());
   }

   @Test
   void invalidCurveSamplesFallBackToLinearWithoutRetainingTheCurve() {
      AtomicLong clock = new AtomicLong();
      AtomicLong calls = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setTarget(1.0F, 1000L);
      clock.set(500L * MILLIS);
      assertEquals(0.5F, animation.getValue(p -> {
         calls.incrementAndGet();
         return Float.NaN;
      }), 0.000001F);
      assertEquals(1L, calls.get());
      animation.setTarget(0.0F, 1000L);
      assertEquals(1L, calls.get());
      assertEquals(0.5F, animation.getValue(), 0.000001F);
      clock.set(1000L * MILLIS);
      assertEquals(0.25F, animation.getValue(p -> Float.POSITIVE_INFINITY), 0.000001F);
      assertEquals(0.25F, animation.getValue(p -> null), 0.000001F);
   }

   @Test
   void unrepresentableOvershootFallsBackButFiniteOvershootIsPreserved() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setTarget(Float.MAX_VALUE, 1000L);
      clock.set(500L * MILLIS);
      assertEquals(Float.MAX_VALUE * 0.5F, animation.getValue(p -> 2.0F));
      assertEquals(Float.MAX_VALUE * 0.75F, animation.getValue(p -> 0.75F));
   }

   @Test
   void reversalBeforeFirstMovementSettlesWithoutFurtherSampling() {
      AtomicLong clock = new AtomicLong();
      AtomicLong reads = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      animation.setValue(12F);
      animation.setTarget(80F, 250L);
      animation.setTarget(12F, 250L);
      long settledReads = reads.get();
      for (int i = 0; i < 100; i++) {
         clock.addAndGet(MILLIS);
         assertEquals(12F, animation.getValue(p -> {
            throw new AssertionError("Zero-distance segment evaluated easing");
         }));
      }
      assertEquals(settledReads, reads.get());
      animation.setTarget(22F, 100L);
      clock.addAndGet(50L * MILLIS);
      assertEquals(17F, animation.getValue());
   }

   @Test
   void retargetingToCurrentSampleSettlesButDifferentTargetStillInterpolates() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      animation.setTarget(100F, 100L);
      clock.set(50L * MILLIS);
      animation.setTarget(50F, 100L);
      assertEquals(50F, animation.getValue());
      clock.addAndGet(50L * MILLIS);
      assertEquals(50F, animation.getValue());
      animation.setTarget(0F, 100L);
      clock.addAndGet(50L * MILLIS);
      assertEquals(25F, animation.getValue());
   }

   @Test
   void timedWrapperRetargetsFromOneClockSampleEvenBeforeFirstRender() {
      AtomicLong clock = new AtomicLong();
      AtomicLong reads = new AtomicLong();
      var animation = new FloatAnimation(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      var wrapper = new InterpolatedFloat(() -> 1F, true, 1000L, animation);
      wrapper.setTarget(80F);
      clock.set(500L * MILLIS);
      long before = reads.get();
      wrapper.setTarget(0F);
      assertEquals(before + 1L, reads.get());
      assertEquals(70F, wrapper.previousValue, 0.000001F);
      assertEquals(70F, wrapper.updateAndGet(), 0.000001F);
      clock.set(1000L * MILLIS);
      assertEquals(8.75F, wrapper.updateAndGet(), 0.000001F);
      clock.set(1500L * MILLIS);
      assertEquals(0F, wrapper.updateAndGet());
   }

   @Test
   void timedWrapperLinearRetargetKeepsItsActualOrigin() {
      AtomicLong clock = new AtomicLong();
      var wrapper = new InterpolatedFloat(() -> 1F, false, 1000L, new FloatAnimation(clock::get));
      wrapper.setTarget(100F);
      clock.set(250L * MILLIS);
      wrapper.setTarget(50F);
      assertEquals(25F, wrapper.previousValue);
      assertEquals(25F, wrapper.updateAndGet());
      clock.set(750L * MILLIS);
      assertEquals(37.5F, wrapper.updateAndGet());
   }

   @Test
   void settledLegacyAnimationsNeedNoFrameTimingOrSpeedSupplier() {
      java.util.function.Supplier<Float> unused = () -> {
         throw new AssertionError("Idle animation sampled speed");
      };
      var plain = new InterpolatedFloat(unused, true);
      var clamped = new ClampedInterpolatedFloat(unused, true);
      for (float value : new float[]{-2F, 0F, 0.5F, 1F, 5F}) {
         plain.setValue(value);
         clamped.setValue(value);
         for (int i = 0; i < 100; i++) {
            assertEquals(value, plain.updateAndGet());
            assertEquals(Math.max(0F, Math.min(1F, value)), clamped.updateAndGet());
         }
      }
   }

   @Test
   void legacySettledCheckDoesNotHidePendingTransitionsOrInvalidFields() {
      var animation = new InterpolatedFloat(1F);
      animation.setValue(0F);
      org.junit.jupiter.api.Assertions.assertTrue(animation.isLegacySettled());
      animation.setTarget(1F);
      org.junit.jupiter.api.Assertions.assertFalse(animation.isLegacySettled());
      animation.setValue(1F);
      animation.targetValue = 0F;
      org.junit.jupiter.api.Assertions.assertFalse(animation.isLegacySettled());
      animation.setValue(Float.POSITIVE_INFINITY);
      org.junit.jupiter.api.Assertions.assertFalse(animation.isLegacySettled());
      animation.setValue(Float.NaN);
      org.junit.jupiter.api.Assertions.assertFalse(animation.isLegacySettled());
   }

   @Test
   void rapidAlternatingTargetsRemainContinuousAcrossIrregularFrameIntervals() {
      AtomicLong clock = new AtomicLong();
      var animation = new FloatAnimation(clock::get);
      java.util.function.Function<Float, Float> cubic = p -> {
         float inverse = 1F - p;
         return 1F - inverse * inverse * inverse;
      };
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         long[] intervals = {0L, 1L, 4L, 16L, 33L, 120L, 400L};
         animation.setValue(0F);
         for (int i = 0; i < 1000; i++) {
            clock.addAndGet(intervals[i % intervals.length] * MILLIS);
            float before = animation.getValue(cubic);
            float target = (i & 1) == 0 ? 1F : 0F;
            animation.setTarget(target, 140L);
            assertEquals(before, animation.getValue(cubic), 0.000001F, "retarget " + i);
            clock.addAndGet(7L * MILLIS);
            float after = animation.getValue(cubic);
            org.junit.jupiter.api.Assertions.assertTrue(Float.isFinite(after));
            org.junit.jupiter.api.Assertions.assertTrue(after >= Math.min(before, target) - 0.000001F
               && after <= Math.max(before, target) + 0.000001F);
         }
         clock.addAndGet(140L * MILLIS);
         assertEquals(0F, animation.getValue(cubic));
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void repeatedReducedMotionInterruptionsNeverReplayAnOldSegment() {
      AtomicLong clock = new AtomicLong();
      var animation = new FloatAnimation(clock::get);
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         for (int i = 0; i < 100; i++) {
            float target = (i & 1) == 0 ? 1F : 0F;
            animation.setTarget(target, 100L);
            clock.addAndGet(25L * MILLIS);
            assertEquals(target == 1F ? 0.25F : 0.75F, animation.getValue(), 0.000001F);
            dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(true);
            assertEquals(target, animation.getValue());
            dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
            clock.addAndGet(16L * MILLIS);
            assertEquals(target, animation.getValue());
         }
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void primitiveCurvesMatchLegacyCurvesAcrossIrregularRetargets() {
      AtomicLong clock = new AtomicLong();
      var primitive = new FloatAnimation(clock::get);
      var legacy = new FloatAnimation(clock::get);
      FloatAnimation.Curve curve = p -> p * p * (3 - 2 * p);
      java.util.function.Function<Float, Float> boxed = p -> p * p * (3 - 2 * p);
      boolean previous = dev.schizo.client.gui.UiMotionPolicy.isReducedMotion();
      try {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(false);
         for (int i = 0; i < 1000; i++) {
            clock.addAndGet((i % 41) * MILLIS);
            assertEquals(legacy.getValue(boxed), primitive.getValue(curve));
            float target = (i & 1) == 0 ? 1F : 0F;
            primitive.setTarget(target, 140L);
            legacy.setTarget(target, 140L);
            assertEquals(legacy.getValue(boxed), primitive.getValue(curve));
         }
         clock.addAndGet(140L * MILLIS);
         assertEquals(legacy.getValue(boxed), primitive.getValue(curve));
      } finally {
         dev.schizo.client.gui.UiMotionPolicy.setReducedMotion(previous);
      }
   }

   @Test
   void primitiveCurveNeverCallsBoxedBridgeAndInvalidResultFallsBack() {
      AtomicLong clock = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(clock::get);
      FloatAnimation.Curve primitive = new FloatAnimation.Curve() {
         @Override public float sample(float p) { return p * p; }
         @Override public Float apply(Float p) { throw new AssertionError("boxed bridge invoked"); }
      };
      animation.setTarget(1F, 1000L);
      clock.set(500L * MILLIS);
      assertEquals(0.25F, animation.getValue(primitive));
      animation.setTarget(0F, 500L);
      assertEquals(0.25F, animation.getValue(primitive));
      clock.addAndGet(250L * MILLIS);
      assertEquals(0.1875F, animation.getValue(primitive));
      FloatAnimation.Curve invalid = p -> Float.NaN;
      assertEquals(0.125F, animation.getValue(invalid));
      animation.setTarget(1F, 500L);
      assertEquals(0.125F, animation.getValue());
   }

   @Test
   void roundedProgressDoesNotSettleBeforeTheDurationBoundary() {
      AtomicLong clock = new AtomicLong();
      AtomicLong reads = new AtomicLong();
      FloatAnimation animation = new FloatAnimation(() -> {
         reads.incrementAndGet();
         return clock.get();
      });
      animation.setTarget(1.0F, 1000L);
      clock.set(1000L * MILLIS - 1L);
      animation.getValue();
      long before = reads.get();
      clock.incrementAndGet();
      assertEquals(1.0F, animation.getValue());
      assertEquals(before + 1L, reads.get());
      animation.getValue();
      assertEquals(before + 1L, reads.get());
   }
}
