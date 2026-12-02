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
   private static volatile boolean reducedMotion;

   private UiMotionPolicy() {
   }

   public static boolean isReducedMotion() {
      return reducedMotion;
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

   public static void setReducedMotion(boolean reduced) {
      reducedMotion = reduced;
   }
}
