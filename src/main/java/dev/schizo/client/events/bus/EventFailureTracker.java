/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.events.bus;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;

/** Bounded diagnostics for event listener failures without changing dispatch semantics. */
public final class EventFailureTracker {
   public static final int DEFAULT_CAPACITY = 64;
   public static final EventFailureTracker GLOBAL = new EventFailureTracker(DEFAULT_CAPACITY);

   private final int capacity;
   private final ArrayDeque<FailureSnapshot> recent = new ArrayDeque<>();
   private long totalFailures;
   private Object generation = new Object();

   public EventFailureTracker(int capacity) {
      if (capacity < 1) {
         throw new IllegalArgumentException("Event failure capacity must be positive");
      }
      this.capacity = capacity;
   }

   public void record(EventListener listener, Object event, Throwable failure) {
      Objects.requireNonNull(listener, "listener");
      Objects.requireNonNull(event, "event");
      Objects.requireNonNull(failure, "failure");

      final Object recordingGeneration;
      synchronized (this) { recordingGeneration = this.generation; }
      // Resolve diagnostics outside the lock: custom listener/Throwable methods may reenter.
      FailureSnapshot snapshot;
      try {
         snapshot = new FailureSnapshot(
            listener.diagnosticName(),
            event.getClass().getSimpleName(),
            failure.getClass().getSimpleName(),
            truncate(failure.getMessage(), 240),
            Thread.currentThread().getName()
         );
      } catch (RuntimeException | Error diagnosticFailure) {
         synchronized (this) {
            if (recordingGeneration == this.generation) this.totalFailures++;
         }
         throw diagnosticFailure;
      }
      synchronized (this) {
         if (recordingGeneration != this.generation) return;
         this.totalFailures++;
         if (this.recent.size() == this.capacity) this.recent.removeLast();
         this.recent.addFirst(snapshot);
      }
   }

   public synchronized long totalFailures() {
      return this.totalFailures;
   }

   public synchronized List<FailureSnapshot> recentFailures() {
      return List.copyOf(this.recent);
   }

   public synchronized void reset() {
      // Discard any diagnostic collection that began before this reset.
      this.generation = new Object();
      this.totalFailures = 0L;
      this.recent.clear();
   }

   private static String truncate(String value, int maximumLength) {
      if (value == null || value.length() <= maximumLength) {
         return value;
      }
      return value.substring(0, maximumLength);
   }

   public record FailureSnapshot(
      String listener,
      String eventType,
      String failureType,
      String message,
      String threadName
   ) {
   }
}
