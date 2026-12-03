/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.utils;

import dev.schizo.client.gui.UiMotionPolicy;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.Objects;
import net.minecraft.util.Mth;

public class FloatAnimation {
   /** Built-in curves use primitive floats; legacy Function callbacks remain supported. */
   @FunctionalInterface
   public interface Curve extends Function<Float, Float> {
      float sample(float progress);

      @Override
      default Float apply(Float progress) {
         return this.sample(progress);
      }
   }

   private final LongSupplier nanoTime;
   private float startValue;
   private float targetValue;
   private long startedAtNanos;
   private long durationNanos;
   private long lastSampledNanos;
   private long motionRevision;
   // The most recently sampled curve determines continuity on retargeting.
   private Function lastEasing;

   public FloatAnimation() {
      this(System::nanoTime);
   }

   FloatAnimation(LongSupplier nanoTime) {
      this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
   }

   public float getValue() {
      if (this.settleIfIdleOrReduced()) return this.targetValue;
      return this.valueAt(this.sampleTime(), null);
   }

   public void setValue(float value) {
      requireFinite(value);
      this.startValue = value;
      this.targetValue = value;
      this.durationNanos = 0L;
      this.lastEasing = null;
   }

   /**
    * For callers that always request a positive duration, skip computing that
    * duration when the boolean target is unchanged. Reduced motion must still
    * settle an active segment even if no sample is requested this frame.
    */
   public boolean needsTimedTarget(boolean targetState) {
      return this.needsTimedTarget(targetState ? 1F : 0F);
   }

   /** Same guard for continuous targets, such as a panel's wheel offset. */
   public boolean needsTimedTarget(float targetValue) {
      return this.targetValue != targetValue
         || (this.durationNanos > 0L && this.motionInterrupted());
   }

   public void setTarget(boolean targetState, long newDurationMillis) {
      float decodedTarget = targetState ? 1.0F : 0.0F;
      this.setTarget(decodedTarget, newDurationMillis);
   }

   /**
    * Samples an easing curve. The last successfully sampled curve is also used
    * to evaluate the old segment when its target changes. Curves should be
    * deterministic and side-effect free. A null or numerically invalid curve
    * sample falls back to linear interpolation, without retaining that curve.
    */
   public float getValue(Function easing) {
      if (this.settleIfIdleOrReduced()) return this.targetValue;
      return this.valueAt(this.sampleTime(), easing);
   }

   public void setTarget(float newTargetValue, long newDurationMillis) {
      this.retarget(newTargetValue, newDurationMillis, this.lastEasing);
   }

   /** Sample the old segment exactly once and return the new interpolation origin.
    * An explicit curve lets elapsed-time wrappers establish the correct easing
    * even if the old segment has not yet been rendered.
    */
   float retarget(float newTargetValue, long newDurationMillis, Function easing) {
      requireFinite(newTargetValue);
      long revision = UiMotionPolicy.motionRevision();
      if (newDurationMillis <= 0L || (revision & 1L) != 0L) {
         this.setValue(newTargetValue);
         return newTargetValue;
      }
      // A segment invalidated while hidden must not become the origin of a new animation.
      this.settleIfIdleOrReduced();
      if (this.targetValue != newTargetValue) {
         long nowNanos = this.sampleTime();
         float sampled = this.valueAt(nowNanos, easing);
         // A rapid reversal can return to the still-displayed value. There is
         // no segment to animate, and a settled control needs no clock reads.
         if (Float.compare(sampled, newTargetValue) == 0) {
            this.setValue(newTargetValue);
            return newTargetValue;
         }
         this.startValue = sampled;
         this.targetValue = newTargetValue;
         this.startedAtNanos = nowNanos;
         this.durationNanos = TimeUnit.MILLISECONDS.toNanos(newDurationMillis);
         this.motionRevision = revision;
      }
      return this.startValue;
   }

   /** Preserve the displayed value and deadline when the timed wrapper switches curves. */
   float changeEasing(Function oldEasing) {
      if (this.settleIfIdleOrReduced()) return this.targetValue;
      long now = this.sampleTime();
      float sampled = this.valueAt(now, oldEasing);
      if (this.durationNanos > 0L) {
         this.durationNanos -= now - this.startedAtNanos;
         this.startedAtNanos = now;
         this.startValue = sampled;
         this.lastEasing = null;
      }
      return sampled;
   }

   /** Signed subtraction also preserves normal nanoTime wraparound. Ignore regressing samples. */
   private long sampleTime() {
      long now = this.nanoTime.getAsLong();
      if (this.durationNanos > 0L && now - this.lastSampledNanos < 0L) return this.lastSampledNanos;
      this.lastSampledNanos = now;
      return now;
   }

   private boolean motionInterrupted() {
      return this.motionRevision != UiMotionPolicy.motionRevision();
   }

   private boolean settleIfIdleOrReduced() {
      if(this.durationNanos<=0L) return true;
      if(this.motionInterrupted()) {
         this.setValue(this.targetValue);
         return true;
      }
      return false;
   }

   private float valueAt(long nowNanos, Function easing) {
      float progress = this.progressAt(nowNanos);
      if(progress>=1.0F) {
         this.setValue(this.targetValue);
         return this.targetValue;
      }
      // Double intermediates prevent opposite finite float endpoints from
      // overflowing when calculating their difference.
      if (progress <= 0.0F) {
         this.lastEasing = easing;
         return this.startValue;
      }
      if (easing != null) {
         float fraction;
         if (easing instanceof Curve curve) {
            fraction = curve.sample(progress);
         } else {
            Object result = easing.apply(progress);
            fraction = result instanceof Float number ? number : Float.NaN;
         }
         if (Float.isFinite(fraction)) {
            float eased = (float)this.interpolate(fraction);
            if (Float.isFinite(eased)) {
               this.lastEasing = easing;
               return eased;
            }
         }
      }
      this.lastEasing = null;
      return (float)this.interpolate(progress);
   }

   private double interpolate(float fraction) {
      return (double)this.startValue + (double)fraction
         * ((double)this.targetValue - this.startValue);
   }

   private static void requireFinite(float value) {
      if (!Float.isFinite(value)) {
         throw new IllegalArgumentException("Animation value must be finite");
      }
   }

   private float progressAt(long nowNanos) {
      if (this.durationNanos <= 0L) {
         return 1.0F;
      }

      long elapsedNanos = nowNanos - this.startedAtNanos;
      if (elapsedNanos >= this.durationNanos) {
         return 1.0F;
      }

      float progress = (float)elapsedNanos / (float)this.durationNanos;
      // Rounding a still-in-flight ratio to 1 must not settle the animation early.
      return Mth.clamp(progress, 0.0F, Math.nextDown(1.0F));
   }
}
