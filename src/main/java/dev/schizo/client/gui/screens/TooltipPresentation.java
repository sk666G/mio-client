package dev.schizo.client.gui.screens;

/** Monotonic hover timing, independent of render frequency. Never retain stale tooltip text. */
final class TooltipPresentation {
   static final long DELAY_NANOS = 180_000_000L;
   static final long FADE_NANOS = 110_000_000L;
   static final float MIN_VISIBLE_OPACITY = 0.94F;
   private String candidate;
   private long started;

   void reset() {
      this.candidate = null;
      this.started = 0;
   }

   float opacity(String text, long now, boolean blocked, boolean reducedMotion) {
      return this.opacity(text, now, blocked, reducedMotion, 1F);
   }

   float opacity(String text, long now, boolean blocked, boolean reducedMotion, float speed) {
      if (blocked || text == null || text.isBlank()) {
         reset();
         return 0;
      }
      // The first line is the heading. Dynamic details (for example runtime status)
      // can change without repeatedly restarting the hover timer.
      int newline = text.indexOf('\n');
      String heading = newline < 0 ? text : text.substring(0, newline);
      if (!heading.equals(this.candidate) || now - this.started < 0) {
         this.candidate = heading;
         this.started = now;
      }
      long elapsed = now - this.started;
      if (elapsed < DELAY_NANOS) return 0;
      if (reducedMotion) return 1;
      long fadeMillis = dev.schizo.client.gui.UiMotionPolicy.durationMillis(FADE_NANOS / 1_000_000L, speed);
      float t = Math.clamp((elapsed - DELAY_NANOS) / (fadeMillis * 1_000_000F), 0.0F, 1.0F);
      return MIN_VISIBLE_OPACITY + (1F - MIN_VISIBLE_OPACITY) * t * t * (3 - 2 * t);
   }
}
