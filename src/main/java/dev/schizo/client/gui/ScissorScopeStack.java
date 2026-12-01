package dev.schizo.client.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Render-thread-confined clipping ownership. Each frame remembers its actual predecessor. */
final class ScissorScopeStack {
   record Snapshot(boolean enabled, ScissorBounds bounds) {}
   private record Entry(ScissorBounds guiBounds, Snapshot previous) {}

   private final Deque<Entry> entries = new ArrayDeque<>();
   private final Supplier<Snapshot> capture;
   private final Consumer<Snapshot> apply;
   private final Function<ScissorBounds, ScissorBounds> convert;

   ScissorScopeStack(Supplier<Snapshot> capture, Consumer<Snapshot> apply,
                     Function<ScissorBounds, ScissorBounds> convert) {
      this.capture = capture;
      this.apply = apply;
      this.convert = convert;
   }

   void push(ScissorBounds requested, boolean intersect) {
      Snapshot previous = capture.get();
      Entry parent = entries.peekLast();
      // Intersect in GUI space first to preserve exact empty/touching edges at fractional scale.
      if (intersect && parent != null) requested = requested.intersect(parent.guiBounds());
      ScissorBounds framebuffer = convert.apply(requested);
      if (intersect && previous.enabled()) framebuffer = framebuffer.intersect(previous.bounds());
      Entry entry = new Entry(requested, previous);
      entries.addLast(entry);
      // Keep logical nesting even if the actual framebuffer clip is unchanged.
      // Pop still restores the captured predecessor after external state changes.
      if (previous.enabled() && framebuffer.equals(previous.bounds())) return;
      try {
         apply.accept(new Snapshot(true, framebuffer));
      } catch (RuntimeException | Error failure) {
         entries.removeLast();
         try {
            apply.accept(previous);
         } catch (RuntimeException | Error cleanupFailure) {
            if (failure != cleanupFailure) failure.addSuppressed(cleanupFailure);
         }
         throw failure;
      }
   }

   void pop() {
      Entry entry = entries.getLast();
      // Retain the predecessor if restoration throws, allowing a deliberate retry.
      apply.accept(entry.previous());
      entries.removeLast();
   }
}
