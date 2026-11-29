package dev.schizo.client.render;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

/** Render-side request policy; only the tick path owns attempts. */
public final class FontReloadAttempts<C> {
   public enum Result { READY, DEFERRED, FAILED, SKIPPED }

   private C failedConfiguration;
   private boolean failedWithFallback;

   Result process(C requested, boolean explicitRequest, boolean fallbackAvailable, BooleanSupplier activeMatches,
                  boolean pending, Runnable install, Consumer<RuntimeException> report) {
      Objects.requireNonNull(requested);
      if (activeMatches.getAsBoolean()) {
         this.failedConfiguration = null;
         return Result.READY;
      }
      // Losing the last usable atlas is a new recovery opportunity, even if
      // the requested configuration previously failed while a fallback existed.
      if (!explicitRequest && requested.equals(this.failedConfiguration)
            && (!this.failedWithFallback || fallbackAvailable)) return Result.SKIPPED;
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
         this.failedWithFallback = fallbackAvailable;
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
