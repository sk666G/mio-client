package dev.schizo.client.gui.screens;

import dev.schizo.client.gui.UiMotionPolicy;
import java.util.Objects;
import java.util.function.LongSupplier;

/** Monotonic screen fade lifecycle, with deterministic clock and motion-policy inputs. */
final class ScreenTransitionTiming {
   private final long duration;
   private final LongSupplier nanoTime;
   private final LongSupplier motionRevision;
   private long started;
   private long lastSample;
   private long revision;
   private boolean closing;
   private boolean settled = true;

   ScreenTransitionTiming(long duration) {
      this(duration, System::nanoTime, UiMotionPolicy::motionRevision);
   }

   ScreenTransitionTiming(long duration, LongSupplier nanoTime, LongSupplier motionRevision) {
      this.duration = duration;
      this.nanoTime = Objects.requireNonNull(nanoTime);
      this.motionRevision = Objects.requireNonNull(motionRevision);
   }

   void open(boolean skip) {
      closing = false;
      revision = motionRevision.getAsLong();
      settled = skip || duration <= 0L || (revision & 1L) != 0L;
      if (!settled) started = lastSample = nanoTime.getAsLong();
   }

   void close() {
      if (closing) return;
      long nextRevision = motionRevision.getAsLong();
      if (duration <= 0L || (nextRevision & 1L) != 0L) {
         closing = settled = true;
         return;
      }
      // A reduced-motion pulse may have completed opening between render samples.
      if (revision != nextRevision) settled = true;
      long now = sampleTime();
      float current = settled ? 1F : sampleAt(now);
      closing = true;
      revision = nextRevision;
      settled = current <= 0F;
      if (!settled) started = closingStart(now, duration, current);
   }

   float opacity() {
      if (!settled && revision != motionRevision.getAsLong()) settled = true;
      return settled ? (closing ? 0F : 1F) : sampleAt(sampleTime());
   }

   boolean complete() {
      if (!closing) return false;
      opacity();
      return settled;
   }

   private long sampleTime() {
      long now = nanoTime.getAsLong();
      // Signed subtraction tolerates nanoTime wraparound without permitting rewinds.
      if (!settled && now - lastSample < 0L) return lastSample;
      lastSample = now;
      return now;
   }

   private float sampleAt(long now) {
      if (now - started >= duration) {
         settled = true;
         return closing ? 0F : 1F;
      }
      return opacity(now, started, duration, closing);
   }

   static float opacity(long now, long started, long duration, boolean closing) {
      if (duration <= 0) return closing ? 0F : 1F;
      float progress = (float)Math.clamp((double)(now - started) / duration, 0.0, 1.0);
      return closing ? 1F - progress : progress;
   }

   static long closingStart(long now, long duration, float currentOpacity) {
      float opacity = Float.isFinite(currentOpacity) ? Math.clamp(currentOpacity, 0F, 1F) : 1F;
      return now - Math.round((1.0 - opacity) * Math.max(0L, duration));
   }

   static boolean complete(long now, long started, long duration, boolean reducedMotion) {
      return reducedMotion || duration <= 0 || now - started >= duration;
   }
}
