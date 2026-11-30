package dev.schizo.client.gui.screens;

/** Consistent timing for Studio animations; invalid configuration falls back to normal speed. */
final class StudioMotionTiming {
   private StudioMotionTiming() {}

   static long durationMillis(long baseMillis, float speed) {
      if (baseMillis <= 0L) return 0L;
      if (!Float.isFinite(speed) || speed <= 0.0F) speed = 1.0F;
      double bounded = Math.max(0.5, Math.min(2.5, speed));
      return Math.max(1L, Math.round(baseMillis / bounded));
   }
}
