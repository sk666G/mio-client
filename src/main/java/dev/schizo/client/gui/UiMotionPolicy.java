/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui;

/** Process-local accessibility policy shared by UI animation primitives. */
public final class UiMotionPolicy {
   // Even revisions permit animation; odd revisions request reduced motion.
   // A revision change also invalidates segments that were not sampled while reduced motion was active.
   private static volatile long motionRevision;

   private UiMotionPolicy() {
   }

   public static boolean isReducedMotion() {
      return (motionRevision & 1L) != 0L;
   }

   public static long motionRevision() {
      return motionRevision;
   }

   /** Scale fixed-duration UI transitions consistently; malformed speed falls back to normal. */
   public static long durationMillis(long baseMillis, float speed) {
      if (baseMillis <= 0) return 0L;
      double safeSpeed = Float.isFinite(speed) && speed > 0 ? speed : 1.0;
      return Math.max(1L, Math.round(baseMillis / safeSpeed));
   }

   /** Monotone ease-out: immediate wheel response and a gentle stop without overshoot. */
   public static float scrollProgress(float progress) {
      return progress * (2F - progress);
   }

   public static synchronized void setReducedMotion(boolean reduced) {
      if (isReducedMotion() != reduced) motionRevision++;
   }
}
