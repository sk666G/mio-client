package dev.schizo.client.render;

import java.util.Objects;
import java.util.function.Predicate;

/** Render-thread ownership of geometry queued against a single atlas generation. */
final class GlyphBatchOwner<T> {
   private T owner;

   /** Reconcile external storage transitions before reusing logical ownership. */
   void reconcile(boolean building, Runnable discard) {
      if (!building) {
         this.owner = null;
      } else if (this.owner == null) {
         // Unowned geometry must never be adopted by a later atlas.
         this.discard(discard);
      }
   }

   void begin(T requested, Predicate<T> active, Runnable start, Runnable discard) {
      Objects.requireNonNull(requested, "requested");
      if (!active.test(requested)) {
         throw new IllegalStateException("Cannot queue glyphs for an obsolete atlas");
      }
      if (this.owner == requested) return;
      if (this.owner != null) {
         if (active.test(this.owner)) {
            throw new IllegalStateException("Cannot mix active glyph atlas generations");
         }
         // External texture invalidation can make previously queued UVs unusable.
         this.discard(discard);
      }
      try {
         start.run();
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, discard);
         throw failure;
      }
      this.owner = requested;
   }

   void flush(Predicate<T> active, Runnable submit, Runnable discard) {
      T pending = this.owner;
      this.owner = null;
      try {
         if (pending != null && active.test(pending)) {
            submit.run();
            return;
         }
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, discard);
         throw failure;
      }
      // Missing or obsolete ownership is never permission to submit geometry.
      discard.run();
   }

   void discard(Runnable discard) {
      this.owner = null;
      discard.run();
   }
}
