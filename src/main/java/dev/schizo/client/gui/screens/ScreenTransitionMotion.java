package dev.schizo.client.gui.screens;

/** Bounded wall-clock fade, preserving the displayed opacity on a reversal. */
final class ScreenTransitionMotion {
   static final long DURATION_NANOS = 180_000_000L;

   private ScreenTransitionMotion() {}

   static float opacity(float from, float to, long elapsedNanos) {
      if (from == to) return to;
      if (elapsedNanos <= 0L) return from;
      // Shorten interrupted fades in proportion to the remaining distance.
      double duration = DURATION_NANOS * Math.abs((double)to - from);
      if (elapsedNanos >= duration) return to;
      double t = elapsedNanos / duration;
      double eased = t * t * (3.0 - 2.0 * t);
      return (float)(from + (to - from) * eased);
   }
}
