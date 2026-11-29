package dev.schizo.client.render;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

/** Render-side request policy; only the tick path owns attempts. */
public final class FontReloadAttempts<C> {
   public enum Result { READY, DEFERRED, FAILED, SKIPPED }

   private C failedConfiguration;

   Result process(C requested, boolean explicitRequest, BooleanSupplier activeMatches,
                  boolean pending, Runnable install, Consumer<RuntimeException> report) {
      Objects.requireNonNull(requested);
      if (activeMatches.getAsBoolean()) {
         this.failedConfiguration = null;
         return Result.READY;
      }
      if (!explicitRequest && requested.equals(this.failedConfiguration)) return Result.SKIPPED;
      if (pending) return Result.DEFERRED;
      try {
         install.run();
         this.failedConfiguration = null;
         return Result.READY;
      } catch (RuntimeException failure) {
         // Installation can throw while retiring the predecessor after the new
         // atlas has already become active. Do not suppress a future resource
         // reload for an atlas that was in fact published.
         this.failedConfiguration = requested;
         try {
            if (activeMatches.getAsBoolean()) this.failedConfiguration = null;
         } catch (RuntimeException inspectionFailure) {
            if (inspectionFailure != failure) failure.addSuppressed(inspectionFailure);
         }
         report.accept(failure);
         return Result.FAILED;
      }
   }
}
