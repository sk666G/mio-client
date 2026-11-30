package dev.schizo.client.gui.screens;

import java.util.Objects;

/** A preview may restore only the layout and history scope it owns. */
final class HudLayoutPreview<T> {
   private final T before;
   private final T expected;
   private final HudLayoutHistory<T> history;
   private final Object scope;
   private final java.util.function.BiPredicate<T, T> equivalent;
   private boolean finished;

   HudLayoutPreview(T before, T expected, HudLayoutHistory<T> history) {
      this(before, expected, history, Objects::equals);
   }

   HudLayoutPreview(T before, T expected, HudLayoutHistory<T> history, java.util.function.BiPredicate<T, T> equivalent) {
      this.before = Objects.requireNonNull(before);
      this.expected = Objects.requireNonNull(expected);
      this.history = Objects.requireNonNull(history);
      this.equivalent = Objects.requireNonNull(equivalent);
      this.scope = history.beginPreview();
   }

   private boolean claim(T current) {
      if (this.finished) return false;
      this.finished = true;
      return this.scope == this.history.scope() && !this.history.hasPendingEdit()
         && this.equivalent.test(this.expected, current);
   }

   boolean commit(T current) {
      if (!this.claim(current)) return false;
      if (!this.equivalent.test(this.before, current)) this.history.record(this.before);
      return true;
   }

   boolean cancel(T current, java.util.function.Consumer<T> restore) {
      Objects.requireNonNull(restore, "restore");
      if (!this.claim(current)) return false;
      this.history.restoreCancellation(this.before, current, restore);
      return true;
   }
}
