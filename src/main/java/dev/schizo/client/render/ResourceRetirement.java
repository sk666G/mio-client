package dev.schizo.client.render;

import java.util.function.Consumer;

/** Retire every detached resource even if one cleanup fails. */
final class ResourceRetirement {
   private ResourceRetirement() {}

   static <T> Throwable retireAll(T[] resources, Consumer<? super T> retire) {
      Throwable failure = null;
      if (resources == null) return null;
      for (T resource : resources) {
         if (resource == null) continue;
         try {
            retire.accept(resource);
         } catch (RuntimeException | Error next) {
            failure = combine(failure, next);
         }
      }
      return failure;
   }

   static Throwable combine(Throwable first, Throwable next) {
      if (first == null) return next;
      if (next != null && first != next) first.addSuppressed(next);
      return first;
   }

   static void rethrow(Throwable failure) {
      if (failure instanceof RuntimeException runtime) throw runtime;
      if (failure instanceof Error error) throw error;
   }
}
