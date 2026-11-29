/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.utils;

import java.util.concurrent.atomic.AtomicReference;

/** Lock-free monotonic-time gate with an exact suppressed count at each grant. */
public final class FailureLogGate {
   private final long intervalNanos;
   // Null means no failure has been logged, independent of the nanoTime origin.
   private final AtomicReference<State> state = new AtomicReference<>();

   public FailureLogGate(long intervalNanos) {
      if (intervalNanos <= 0L) {
         throw new IllegalArgumentException("Log interval must be positive");
      }
      this.intervalNanos = intervalNanos;
   }

   public Decision acquire(long nowNanos) {
      while (true) {
         State previous = this.state.get();
         // Subtract monotonic samples rather than comparing absolute timestamps.
         // This remains valid across signed long wrap for elapsed times < 2^63 ns.
         boolean grant = previous == null || nowNanos - previous.lastGrantNanos >= this.intervalNanos;
         long skipped = previous == null ? 0L : previous.suppressed;
         State replacement = grant
            ? new State(nowNanos, 0L)
            : new State(previous.lastGrantNanos, skipped == Long.MAX_VALUE ? skipped : skipped + 1L);
         if (this.state.compareAndSet(previous, replacement)) {
            return grant ? new Decision(true, skipped) : new Decision(false, 0L);
         }
      }
   }

   private record State(long lastGrantNanos, long suppressed) {}
   public record Decision(boolean shouldLog, long suppressedSinceLastLog) {}
}
