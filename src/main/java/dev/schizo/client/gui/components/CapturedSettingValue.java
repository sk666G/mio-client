package dev.schizo.client.gui.components;

import java.util.Objects;

/**
 * Client-thread edit ownership for continuous and deferred input. Capture the
 * last stored value, advance only after an owned write, and discard a stale
 * gesture rather than replacing an external update.
 */
final class CapturedSettingValue<T> {
   private T expected;
   private boolean active;

   void begin(T value) {
      this.expected = Objects.requireNonNull(value);
      this.active = true;
   }

   boolean matches(T live) {
      return this.active && Objects.equals(this.expected, live);
   }

   void advance(T stored) {
      if (this.active) this.expected = Objects.requireNonNull(stored);
   }

   void clear() {
      this.active = false;
      this.expected = null;
   }
}
