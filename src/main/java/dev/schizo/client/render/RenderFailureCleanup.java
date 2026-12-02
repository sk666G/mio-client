package dev.schizo.client.render;

/** Failure-only cleanup: preserve the original error and attempt every independent action. */
final class RenderFailureCleanup {
   private RenderFailureCleanup() {}

   static void run(Runnable produce, Runnable... cleanup) {
      try {
         produce.run();
      } catch (RuntimeException | Error failure) {
         suppress(failure, cleanup);
         throw failure;
      }
   }

   static void suppress(Throwable primary, Runnable... actions) {
      for (Runnable action : actions) {
         try {
            action.run();
         } catch (RuntimeException | Error cleanupFailure) {
            if (cleanupFailure != primary) primary.addSuppressed(cleanupFailure);
         }
      }
   }
}
