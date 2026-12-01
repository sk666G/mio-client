package dev.schizo.client.modules.misc;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Fail closed: suppress the vanilla file only after confirmed processing success. */
final class ScreenshotSaveDecision {
   private ScreenshotSaveDecision() { }

   static boolean suppressVanilla(boolean requested, CompletableFuture<Boolean> result, long timeoutMillis) {
      if (!requested) return false;
      try {
         return Boolean.TRUE.equals(result.get(timeoutMillis, TimeUnit.MILLISECONDS));
      } catch (InterruptedException interrupted) {
         Thread.currentThread().interrupt();
         return false;
      } catch (ExecutionException | TimeoutException | java.util.concurrent.CancellationException failure) {
         return false;
      }
   }
}
