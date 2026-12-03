package dev.schizo.client.utils.world;

import java.util.Objects;
import java.util.function.Supplier;

/** A single resource derived from one live level's registries. Client-thread confined. */
final class WorldScopedResource<T> {
   private Object owner;
   private T resource;

   boolean synchronize(Object level) {
      if (owner == level) return false;
      clear();
      owner = level;
      return true;
   }

   T getOrCreate(Supplier<? extends T> factory) {
      if (owner == null) throw new IllegalStateException("No live world owns this resource");
      if (resource == null) resource = Objects.requireNonNull(factory.get());
      return resource;
   }

   void clear() {
      resource = null;
      owner = null;
   }
}
