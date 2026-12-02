package dev.schizo.client.gui.components;

import java.util.Objects;
import java.util.function.LongSupplier;

/** A bounded elapsed-time pulse; reduced motion uses a steady highlight. */
final class SearchHighlight {
   private static final long HALF_PULSE_NANOS = 150_000_000L;
   private static final long DURATION_NANOS = 6L * HALF_PULSE_NANOS;
   private final LongSupplier nanoTime;
   private long startedAt;
   private boolean active;

   SearchHighlight() { this(System::nanoTime); }

   SearchHighlight(LongSupplier nanoTime) { this.nanoTime = Objects.requireNonNull(nanoTime); }

   void start() {
      this.startedAt = this.nanoTime.getAsLong();
      this.active = true;
   }

   float sample(boolean reducedMotion) {
      if (!this.active) return 0F;
      long elapsed = this.nanoTime.getAsLong() - this.startedAt;
      if (elapsed < 0L || elapsed >= DURATION_NANOS) {
         this.active = false;
         return 0F;
      }
      if (reducedMotion) return 1F;
      long phase = elapsed % (2L * HALF_PULSE_NANOS);
      return (float)Math.min(phase, 2L * HALF_PULSE_NANOS - phase) / HALF_PULSE_NANOS;
   }
}
