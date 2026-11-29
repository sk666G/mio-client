package dev.schizo.client.render;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Registration may throw either before or after the manager assumes ownership. */
final class TexturePublication {
   private TexturePublication() {}

   static <T> void register(T replacement, Supplier<?> lookup,
                            Consumer<T> publish, Consumer<T> dispose) {
      try {
         publish.accept(replacement);
      } catch (RuntimeException | Error failure) {
         // Unknown ownership is not permission to close a possibly live texture.
         try {
            if (lookup.get() != replacement) dispose.accept(replacement);
         } catch (RuntimeException | Error cleanupFailure) {
            if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
         }
         throw failure;
      }
   }
}
