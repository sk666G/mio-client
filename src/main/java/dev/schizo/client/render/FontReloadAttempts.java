package dev.schizo.client.render;

import java.util.Objects;
import java.util.function.Consumer;

/** Render-side request policy; only the tick path owns attempts. */
public final class FontReloadAttempts<C> {
   public enum Result { READY, DEFERRED, FAILED, SKIPPED }

   private C failedConfiguration;

   Result process(C requested, boolean explicitRequest, boolean activeMatches,
                  boolean pending, Runnable install, Consumer<RuntimeException> report) {
      Objects.requireNonNull(requested);
      if (activeMatches) {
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
         this.failedConfiguration = requested;
         report.accept(failure);
         return Result.FAILED;
      }
   }
}
