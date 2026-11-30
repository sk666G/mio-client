package dev.schizo.client.modules.misc;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class ScreenshotSaveDecisionTest {
   @Test void onlyConfirmedSuccessSuppressesTheVanillaSave() {
      assertTrue(ScreenshotSaveDecision.suppressVanilla(true, CompletableFuture.completedFuture(true), 10));
      assertFalse(ScreenshotSaveDecision.suppressVanilla(true, CompletableFuture.completedFuture(false), 10));
      assertFalse(ScreenshotSaveDecision.suppressVanilla(true, CompletableFuture.failedFuture(new IllegalStateException()), 10));
      assertFalse(ScreenshotSaveDecision.suppressVanilla(true, new CompletableFuture<>(), 0));
      assertFalse(ScreenshotSaveDecision.suppressVanilla(false, new CompletableFuture<>(), 10));
   }

   @Test void interruptionPreservesTheSaveAndInterruptStatus() {
      Thread.currentThread().interrupt();
      try {
         assertFalse(ScreenshotSaveDecision.suppressVanilla(true, new CompletableFuture<>(), 10));
         assertTrue(Thread.currentThread().isInterrupted());
      } finally {
         Thread.interrupted();
      }
   }
}
