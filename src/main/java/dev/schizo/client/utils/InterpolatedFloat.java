/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.utils;

import dev.schizo.client.utils.math.MathConstants;
import dev.schizo.client.utils.FrameTiming;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.UiMotionPolicy;

import java.util.function.Supplier;

public class InterpolatedFloat {
   public float currentValue;
   public float targetValue;
   public float previousValue;
   protected boolean easingEnabled;
   protected Supplier speedSupplier;
   private FloatAnimation timedAnimation;
   private long baseDurationMillis;
   private static final FloatAnimation.Curve EASE_OUT = p -> {
      float inverse = 1.0F - p;
      return 1.0F - inverse * inverse * inverse;
   };

   public float getValue() {
      return this.currentValue;
   }

   public void setTarget(float value) {
      if (this.timedAnimation != null) {
         if (!Float.isFinite(value)) return;
         if (UiMotionPolicy.isReducedMotion()) {
            this.setValue(value);
            return;
         }
         if (this.targetValue != value) {
            Object speed = this.speedSupplier.get();
            float multiplier = speed instanceof Number number ? number.floatValue() : 1.0F;
            this.previousValue = this.timedAnimation.retarget(value,
               UiMotionPolicy.durationMillis(this.baseDurationMillis, multiplier),
               this.easingEnabled ? EASE_OUT : null);
            this.currentValue = this.previousValue;
            this.targetValue = value;
         }
         return;
      }
      if (this.currentValue != value) {
         this.previousValue = this.currentValue;
         this.currentValue = value;
         this.targetValue = value;
      }
   }

   public InterpolatedFloat(float speed, boolean easingEnabled) {
      this.speedSupplier = () -> speed;
      this.easingEnabled = easingEnabled;
   }

   public InterpolatedFloat(Supplier speedSupplier, boolean easingEnabled) {
      this.speedSupplier = speedSupplier;
      this.easingEnabled = easingEnabled;
   }

   /** Opt-in fixed-duration mode; legacy constructors retain their original semantics. */
   public InterpolatedFloat(Supplier speedSupplier, boolean easingEnabled, long baseDurationMillis) {
      this(speedSupplier, easingEnabled, baseDurationMillis, new FloatAnimation());
   }

   InterpolatedFloat(Supplier speedSupplier, boolean easingEnabled, long baseDurationMillis, FloatAnimation animation) {
      this(speedSupplier, easingEnabled);
      if (baseDurationMillis <= 0) throw new IllegalArgumentException("Positive duration required");
      this.baseDurationMillis = baseDurationMillis;
      this.timedAnimation = java.util.Objects.requireNonNull(animation);
      this.timedAnimation.setValue(0);
   }

   protected boolean usesElapsedTime() { return this.timedAnimation != null; }

   /** Legacy fields are public: checking only the target can miss a newly queued transition. */
   protected final boolean isLegacySettled() {
      return Float.isFinite(this.currentValue)
         && Float.compare(this.currentValue, this.previousValue) == 0
         && Float.compare(this.currentValue, this.targetValue) == 0;
   }

   private float sampleTimed() {
      return this.easingEnabled ? this.timedAnimation.getValue(EASE_OUT) : this.timedAnimation.getValue();
   }

   public InterpolatedFloat(float speed) {
      this(speed, true);
   }

   public float updateAndGet() {
      if (this.timedAnimation != null) {
         this.currentValue = this.sampleTimed();
         if (this.currentValue == this.targetValue) this.previousValue = this.targetValue;
         return this.currentValue;
      }
      if (this.isLegacySettled()) return this.currentValue;
      if (UiMotionPolicy.isReducedMotion()) {
         this.setValue(this.targetValue);
         return this.currentValue;
      }
      FrameTiming frameTiming = ClientContext.frameTiming;
      float frameArgument = 0.5F;

      float frameFactor = frameTiming.getFrameFactor(frameArgument);
      Float speedValue = (Float)this.speedSupplier.get();
      float interpolationFactor = frameFactor * speedValue;

      if (this.easingEnabled) {
         float factorOffset = interpolationFactor - 1.0F;
         interpolationFactor = (float)(1.0D - (double)factorOffset * Math.pow(factorOffset, 3.0D));
      }

      this.currentValue = this.previousValue + (this.currentValue - this.previousValue) * interpolationFactor;
      boolean shouldSnap = this.currentValue == this.targetValue;
      if (!shouldSnap) {
         float remainingDifference = this.targetValue - this.currentValue;
         shouldSnap = Math.abs(remainingDifference) < MathConstants.HALF;
      }
      if (shouldSnap) {
         float snapValue = this.targetValue;
         this.setValue(snapValue);
      }

      int frameLimit = ClientContext.frameTiming.getFramesPerSecond();

      if (frameLimit <= 15) {
         this.setValue(this.targetValue);
      }
      return this.currentValue;
   }

   public void setValue(float value) {
      if (this.timedAnimation != null) this.timedAnimation.setValue(value);
      this.previousValue = value;
      this.currentValue = value;
      this.targetValue = value;
   }

   public void setEasingEnabled(boolean easingEnabled) {
      if (this.easingEnabled == easingEnabled) return;
      if (this.timedAnimation != null) {
         this.currentValue = this.timedAnimation.changeEasing(this.easingEnabled ? EASE_OUT : null);
         this.previousValue = this.currentValue;
      }
      this.easingEnabled = easingEnabled;
   }

   public void setSpeedSupplier(Supplier speedSupplier) {
      this.speedSupplier = speedSupplier;
   }

   public Supplier getSpeedSupplier() {
      return this.speedSupplier;
   }

}
