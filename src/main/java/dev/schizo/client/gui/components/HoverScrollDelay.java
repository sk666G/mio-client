package dev.schizo.client.gui.components;

import java.util.Objects;
import java.util.function.LongSupplier;

/** Monotonic hover dwell timer with no clock reads while idle. */
final class HoverScrollDelay {
   private static final long DELAY_NANOS = 750_000_000L;
   private final LongSupplier nanoTime;
   private boolean hovering;
   private long startedAt;

   HoverScrollDelay() { this(System::nanoTime); }
   HoverScrollDelay(LongSupplier nanoTime) { this.nanoTime = Objects.requireNonNull(nanoTime); }

   void reset() { this.hovering = false; }

   boolean ready(boolean hovered) {
      if (!hovered) {
         this.reset();
         return false;
      }
      long now = this.nanoTime.getAsLong();
      if (!this.hovering || now - this.startedAt < 0L) {
         this.hovering = true;
         this.startedAt = now;
         return false;
      }
      return now - this.startedAt >= DELAY_NANOS;
   }
}
