package dev.schizo.client.render;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Registration may throw either before or after the manager assumes ownership. */
final class TexturePublication {
   private TexturePublication() {}

   static <T> void register(T replacement, Supplier<?> lookup,
                            Consumer<T> publish, Consumer<T> dispose) {
      register(replacement, lookup, publish, dispose, ignored -> {});
   }

   /** The after-publication action may retire staging data, but not the live texture. */
   static <T> void register(T replacement, Supplier<?> lookup,
                            Consumer<T> publish, Consumer<T> dispose, Consumer<T> afterPublication) {
      try {
         publish.accept(replacement);
      } catch (RuntimeException | Error failure) {
         // Unknown ownership is not permission to close a possibly live texture.
         try {
            if (lookup.get() == replacement) afterPublication.accept(replacement);
            else dispose.accept(replacement);
         } catch (RuntimeException | Error cleanupFailure) {
            if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
         }
         throw failure;
      }
      // Outside the registration catch: a staging cleanup failure must not
      // trigger a second cleanup or disposal of a successfully published texture.
      afterPublication.accept(replacement);
   }
}
