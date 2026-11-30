package dev.schizo.client.utils;

import dev.schizo.client.gui.UiMotionPolicy;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TimedInterpolationTest {
   @Test void elapsedTimeIsIndependentOfUpdateFrequency() {
      boolean old = UiMotionPolicy.isReducedMotion();
      UiMotionPolicy.setReducedMotion(false);
      try {
         var clock = new AtomicLong();
         var frequent = new InterpolatedFloat(() -> 1F, false, 200L, new FloatAnimation(clock::get));
         var sparse = new InterpolatedFloat(() -> 1F, false, 200L, new FloatAnimation(clock::get));
         frequent.setTarget(100);
         sparse.setTarget(100);
         for (int i = 1; i <= 5; i++) {
            clock.set(i * 20_000_000L);
            frequent.setTarget(100);
            frequent.updateAndGet();
         }
         assertEquals(50F, frequent.getValue(), 0.001F);
         assertEquals(frequent.getValue(), sparse.updateAndGet(), 0.001F);
         clock.set(200_000_000L);
         assertEquals(100F, sparse.updateAndGet(), 0.001F);
         assertEquals(100F, sparse.targetValue);
      } finally { UiMotionPolicy.setReducedMotion(old); }
   }

   @Test void interruptionPreservesSampleAndSettlesAtNewTarget() {
      boolean old = UiMotionPolicy.isReducedMotion();
      UiMotionPolicy.setReducedMotion(false);
      try {
         var clock = new AtomicLong();
         var animation = new InterpolatedFloat(() -> 1F, true, 200L, new FloatAnimation(clock::get));
         animation.setTarget(100);
         clock.set(100_000_000L);
         float before = animation.updateAndGet();
         assertEquals(87.5F, before, 0.001F);
         animation.setTarget(0);
         assertEquals(before, animation.updateAndGet(), 0.001F);
         clock.set(300_000_000L);
         assertEquals(0F, animation.updateAndGet());
      } finally { UiMotionPolicy.setReducedMotion(old); }
   }

   @Test void reducedMotionAndExplicitResetSettleImmediately() {
      boolean old = UiMotionPolicy.isReducedMotion();
      UiMotionPolicy.setReducedMotion(false);
      try {
         var clock = new AtomicLong();
         var animation = new InterpolatedFloat(() -> 2F, false, 200L, new FloatAnimation(clock::get));
         animation.setTarget(100);
         clock.set(50_000_000L);
         assertEquals(50F, animation.updateAndGet(), 0.001F);
         UiMotionPolicy.setReducedMotion(true);
         assertEquals(100F, animation.updateAndGet());
         animation.setTarget(10);
         assertEquals(10F, animation.getValue());
         animation.setValue(20);
         assertEquals(20F, animation.updateAndGet());
         assertEquals(20F, animation.previousValue);
         assertEquals(20F, animation.targetValue);
      } finally { UiMotionPolicy.setReducedMotion(old); }
   }
}
