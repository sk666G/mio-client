package dev.schizo.client.managers;

import java.util.Objects;
import java.util.function.Supplier;

/** Render-side lazy publication: only a complete successful construction is retained. */
final class DeferredResource<T> implements Supplier<T> {
   private Supplier<? extends T> factory;
   private T resource;
   private boolean initializing;

   DeferredResource(Supplier<? extends T> factory) {
      this.factory = Objects.requireNonNull(factory);
   }

   @Override
   public T get() {
      if (this.resource != null) return this.resource;
      if (this.initializing) throw new IllegalStateException("Recursive resource initialization");
      this.initializing = true;
      try {
         T candidate = Objects.requireNonNull(this.factory.get(), "resource");
         this.resource = candidate;
         this.factory = null;
         return candidate;
      } finally {
         this.initializing = false;
      }
   }
}
