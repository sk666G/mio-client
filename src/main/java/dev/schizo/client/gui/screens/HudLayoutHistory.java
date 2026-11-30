/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.screens;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.Consumer;

/** A bounded undo/redo history for immutable layout snapshots. */
final class HudLayoutHistory<T> {
   private final int capacity;
   private T pending;
   private boolean restoring;
   private Object scope = new Object();

   Object scope() { return this.scope; }

   /** Starting a new preview supersedes older handles without discarding history. */
   Object beginPreview() {
      this.requireNotRestoring();
      this.scope = new Object();
      return this.scope;
   }
   private final Deque<T> undoStates = new ArrayDeque<>();
   private final Deque<T> redoStates = new ArrayDeque<>();

   HudLayoutHistory(int capacity) {
      if (capacity < 1) {
         throw new IllegalArgumentException("History capacity must be positive");
      }
      this.capacity = capacity;
   }

   boolean hasPendingEdit() {
      return this.pending != null;
   }

   void beginEdit(T before) {
      this.requireNotRestoring();
      if (this.pending == null) {
         this.pending = Objects.requireNonNull(before);
         this.scope = new Object();
      }
   }

   void finishEdit(T after) {
      this.requireNotRestoring();
      if (this.pending != null && !this.pending.equals(after)) {
         this.record(this.pending);
      }
      this.pending = null;
   }

   T cancelEdit() {
      this.requireNotRestoring();
      T before = this.pending;
      this.pending = null;
      return before;
   }

   /** Restore a canceled transaction, recovering its live state if restoration fails. */
   void restoreCancellation(T target, T current, Consumer<T> restore) {
      this.requireNotRestoring();
      if (this.hasPendingEdit()) {
         throw new IllegalStateException("Cancel the pending HUD edit before restoring its layout");
      }
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(current, "current");
      Objects.requireNonNull(restore, "restore");
      this.scope = new Object();
      this.restoring = true;
      boolean rollbackFailed = false;
      try {
         try {
            restore.accept(target);
         } catch (RuntimeException failure) {
            try {
               restore.accept(current);
            } catch (RuntimeException rollbackFailure) {
               rollbackFailed = true;
               if (failure != rollbackFailure) failure.addSuppressed(rollbackFailure);
            }
            throw failure;
         }
      } finally {
         this.restoring = false;
         // A doubly failed restore leaves geometry uncertain; retire incompatible snapshots.
         if (rollbackFailed) this.clear();
      }
   }

   void record(T previousState) {
      this.requireNotRestoring();
      this.pushBounded(this.undoStates, Objects.requireNonNull(previousState, "previousState"));
      this.scope = new Object();
      this.redoStates.clear();
   }

   T undo(T currentState, Consumer<T> restore) {
      return this.move(this.undoStates, this.redoStates, currentState, restore);
   }

   T redo(T currentState, Consumer<T> restore) {
      return this.move(this.redoStates, this.undoStates, currentState, restore);
   }

   private T move(Deque<T> source, Deque<T> destination, T currentState, Consumer<T> restore) {
      this.requireNotRestoring();
      if (this.hasPendingEdit()) {
         throw new IllegalStateException("Finish or cancel the pending HUD edit before restoring history");
      }
      T target = source.peekLast();
      if (target == null) return null;
      Objects.requireNonNull(currentState, "currentState");
      Objects.requireNonNull(restore, "restore");
      // A real restoration attempt invalidates prior preview authority, even if rolled back.
      this.scope = new Object();
      this.restoring = true;
      try {
         try {
            restore.accept(target);
         } catch (RuntimeException failure) {
            try {
               restore.accept(currentState);
            } catch (RuntimeException rollbackFailure) {
               if (failure != rollbackFailure) failure.addSuppressed(rollbackFailure);
            }
            throw failure;
         }
         // Move history only after the actual restoration succeeds.
         source.removeLast();
         this.pushBounded(destination, currentState);
         return target;
      } finally {
         this.restoring = false;
      }
   }

   private void requireNotRestoring() {
      if (this.restoring) throw new IllegalStateException("HUD history restoration is already in progress");
   }

   boolean canUndo() {
      return !this.undoStates.isEmpty();
   }

   boolean canRedo() {
      return !this.redoStates.isEmpty();
   }

   void clear() {
      this.requireNotRestoring();
      this.pending = null;
      this.undoStates.clear();
      this.redoStates.clear();
      this.scope = new Object();
   }

   private void pushBounded(Deque<T> states, T state) {
      states.addLast(state);
      while (states.size() > this.capacity) {
         states.removeFirst();
      }
   }
}
