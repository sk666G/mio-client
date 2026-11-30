package dev.schizo.client.modules.client;

import java.util.List;

/** Client-thread palette changes with best-effort reverse-order rollback. */
final class PaletteTransaction {
   private PaletteTransaction() {}

   record Step(Runnable apply, Runnable rollback) {}

   static void apply(List<Step> steps) {
      int attempted = 0;
      try {
         for (Step step : steps) {
            attempted++;
            step.apply().run();
         }
      } catch (RuntimeException | Error failure) {
         for (int i = attempted - 1; i >= 0; i--) {
            try {
               steps.get(i).rollback().run();
            } catch (RuntimeException | Error rollbackFailure) {
               if (failure != rollbackFailure) failure.addSuppressed(rollbackFailure);
            }
         }
         throw failure;
      }
   }
}
