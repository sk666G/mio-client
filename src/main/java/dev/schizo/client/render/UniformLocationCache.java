package dev.schizo.client.render;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** Program-local locations. OpenGL returns -1 for inactive uniforms; cache those too. */
final class UniformLocationCache {
   private static final int UNRESOLVED = -2;
   private final Object2IntOpenHashMap<String> locations = new Object2IntOpenHashMap<>();
   private final ToIntFunction<String> resolve;

   UniformLocationCache(ToIntFunction<String> resolve) {
      this.resolve = Objects.requireNonNull(resolve);
      this.locations.defaultReturnValue(UNRESOLVED);
   }

   int get(String name) {
      int location = this.locations.getInt(name);
      if (location != UNRESOLVED) return location;
      location = this.resolve.applyAsInt(name);
      if (location < -1) throw new IllegalStateException("Invalid uniform location: " + location);
      this.locations.put(name, location);
      return location;
   }
}
