package dev.schizo.client.gui.screens;

/** Pure monotonic transition timing; close starts from the currently displayed opacity. */
final class ScreenTransitionTiming {
   private ScreenTransitionTiming() {}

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
