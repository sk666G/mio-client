package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ConfigurationSaveGateTest {
   private static void await(CountDownLatch latch) {
      try {
         assertTrue(latch.await(5, TimeUnit.SECONDS), "timed out waiting for test latch");
      } catch (InterruptedException interrupted) {
         Thread.currentThread().interrupt();
         throw new AssertionError(interrupted);
      }
   }

   @Test
   void reservationAndProtectionReadsDoNotWaitForActiveAsyncDiskWrite() throws Exception {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long older = gate.reserveAsyncSave();
      var started = new CountDownLatch(1);
      var release = new CountDownLatch(1);
      var workers = Executors.newFixedThreadPool(2);
      var writes = new AtomicInteger();
      try {
         var oldWrite = workers.submit(() -> gate.runIfCurrent(older, () -> {
            started.countDown();
            await(release);
            assertEquals(0, writes.getAndIncrement());
         }));
         await(started);
         long newer = workers.submit(() -> {
            assertFalse(gate.isSaveSuspended("modules.json"));
            return gate.reserveAsyncSave();
         }).get(2, TimeUnit.SECONDS);
         assertNotEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, newer);
         var newWrite = workers.submit(() -> gate.runIfCurrent(newer, () -> {
            assertEquals(1, writes.getAndIncrement());
         }));
         release.countDown();
         oldWrite.get(5, TimeUnit.SECONDS);
         newWrite.get(5, TimeUnit.SECONDS);
         assertEquals(2, writes.get());
      } finally {
         release.countDown();
         workers.shutdownNow();
      }
   }

   @Test
   void exclusiveLoadRejectsReservationsAcrossNestedLoadsAndRecoversAfterFailure() throws Exception {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long stale = gate.reserveAsyncSave();
      var workers = Executors.newSingleThreadExecutor();
      var writes = new AtomicInteger();
      try {
         assertThrows(IllegalStateException.class, () -> gate.invalidatePendingAndRun(() -> {
            assertEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, gate.reserveAsyncSave());
            try {
               gate.loadAndProtectOnFailure("bad.json", () -> {
                  throw new IOException("invalid");
               });
               fail("load should fail");
            } catch (IOException expected) {
               assertTrue(gate.isSaveSuspended("bad.json"));
            }
            try {
               assertEquals(ConfigurationSaveGate.NO_ASYNC_SAVE,
                  workers.submit(gate::reserveAsyncSave).get(2, TimeUnit.SECONDS));
            } catch (Exception failure) {
               throw new AssertionError(failure);
            }
            throw new IllegalStateException("outer load failed");
         }));
         gate.runIfCurrent(stale, () -> writes.addAndGet(100));
         gate.runIfCurrent(gate.reserveAsyncSave(), writes::incrementAndGet);
         assertEquals(1, writes.get());
      } finally {
         workers.shutdownNow();
      }
   }

   @Test
   void restoreRejectsReservationsUntilProtectionIsPublished() throws IOException {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      gate.restoreAndProtect("modules.json", () -> {
         assertEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, gate.reserveAsyncSave());
      });
      assertTrue(gate.isSaveSuspended("modules.json"));
      assertNotEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, gate.reserveAsyncSave());
   }

   @Test
   void newerAsyncGenerationSupersedesOlderPendingWrite() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long older = gate.reserveAsyncSave();
      long newer = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();

      gate.runIfCurrent(older, () -> writes.addAndGet(10));
      gate.runIfCurrent(newer, writes::incrementAndGet);

      assertEquals(1, writes.get());
   }

   @Test
   void unreservedAndRepeatedGenerationsNeverExecute() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      AtomicInteger writes = new AtomicInteger();
      gate.runIfCurrent(0, writes::incrementAndGet);
      gate.runIfCurrent(ConfigurationSaveGate.NO_ASYNC_SAVE, writes::incrementAndGet);
      assertEquals(0, writes.get());
      long reserved = gate.reserveAsyncSave();
      gate.runIfCurrent(reserved, writes::incrementAndGet);
      gate.runIfCurrent(reserved, writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void abandonedReservationCannotWriteOrReviveOlderWork() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long older = gate.reserveAsyncSave();
      long abandoned = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();

      assertTrue(gate.abandonAsyncSave(abandoned));
      assertFalse(gate.abandonAsyncSave(abandoned));
      gate.runIfCurrent(older, writes::incrementAndGet);
      gate.runIfCurrent(abandoned, writes::incrementAndGet);
      assertEquals(0, writes.get());
      gate.runIfCurrent(gate.reserveAsyncSave(), writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void lateAbandonmentCannotCancelNewerReservationOrReopenShutdown() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long older = gate.reserveAsyncSave();
      long newer = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();

      assertFalse(gate.abandonAsyncSave(older));
      gate.runIfCurrent(newer, writes::incrementAndGet);
      assertEquals(1, writes.get());
      assertFalse(gate.abandonAsyncSave(newer));
      long closing = gate.reserveAsyncSave();
      gate.closeAsyncSaves();
      assertFalse(gate.abandonAsyncSave(closing));
      assertEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, gate.reserveAsyncSave());
      gate.runIfCurrent(closing, writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void failedAsyncWriteConsumesReservationButAllowsNewWork() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long reserved = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();
      assertThrows(IllegalStateException.class, () -> gate.runIfCurrent(reserved, () -> {
         throw new IllegalStateException("write failed");
      }));
      gate.runIfCurrent(reserved, writes::incrementAndGet);
      assertEquals(0, writes.get());
      gate.runIfCurrent(gate.reserveAsyncSave(), writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void synchronousSaveInvalidatesPendingAsyncGeneration() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long pendingAsync = gate.reserveAsyncSave();
      AtomicInteger state = new AtomicInteger();

      gate.invalidatePendingAndRun(() -> state.set(2));
      gate.runIfCurrent(pendingAsync, () -> state.set(1));

      assertEquals(2, state.get());
   }

   @Test
   void asyncSaveReservedAfterSynchronousSaveCanRun() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      AtomicInteger writes = new AtomicInteger();

      gate.invalidatePendingAndRun(writes::incrementAndGet);
      long async = gate.reserveAsyncSave();
      gate.runIfCurrent(async, writes::incrementAndGet);

      assertEquals(2, writes.get());
   }

   @Test
   void closingAsyncSavesInvalidatesPendingWorkAndRejectsNewReservations() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long pendingAsync = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();

      gate.closeAsyncSaves();
      gate.closeAsyncSaves();

      assertEquals(ConfigurationSaveGate.NO_ASYNC_SAVE, gate.reserveAsyncSave());
      gate.runIfCurrent(pendingAsync, writes::incrementAndGet);
      assertEquals(0, writes.get());

      gate.invalidatePendingAndRun(writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void restoringAConfigInvalidatesPendingWritesAndProtectsOnlyThatConfig() throws Exception {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long queuedBeforeRestore = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();
      AtomicInteger restores = new AtomicInteger();

      gate.restoreAndProtect("socials.json", restores::incrementAndGet);

      assertEquals(1, restores.get());
      assertTrue(gate.isSaveSuspended("socials.json"));
      assertFalse(gate.isSaveSuspended("modules.json"));

      gate.runIfCurrent(queuedBeforeRestore, () -> writes.addAndGet(100));
      long afterRestore = gate.reserveAsyncSave();
      gate.runIfCurrent(afterRestore, () -> {
         if (!gate.isSaveSuspended("socials.json")) {
            writes.addAndGet(10);
         }
         if (!gate.isSaveSuspended("modules.json")) {
            writes.incrementAndGet();
         }
      });
      assertEquals(1, writes.get());
   }

   @Test
   void failedRestoreStillInvalidatesPendingSavesButDoesNotFreezeConfig() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long queuedBeforeRestore = gate.reserveAsyncSave();
      AtomicInteger writes = new AtomicInteger();

      assertThrows(IOException.class, () ->
         gate.restoreAndProtect("socials.json", () -> {
            throw new IOException("Restore rejected");
         })
      );

      assertFalse(gate.isSaveSuspended("socials.json"));
      gate.runIfCurrent(queuedBeforeRestore, writes::incrementAndGet);
      assertEquals(0, writes.get());

      long nextSave = gate.reserveAsyncSave();
      gate.runIfCurrent(nextSave, writes::incrementAndGet);
      assertEquals(1, writes.get());
   }

   @Test
   void aSecondRestoreKeepsAllPreviouslyRestoredConfigsProtected() throws Exception {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();

      gate.restoreAndProtect("socials.json", () -> {});
      gate.restoreAndProtect("modules.json", () -> {});

      assertTrue(gate.isSaveSuspended("socials.json"));
      assertTrue(gate.isSaveSuspended("modules.json"));
      assertFalse(gate.isSaveSuspended("waypoints.json"));
   }

   @Test
   void failedLoadProtectsOnlyAffectedConfigFromQueuedAndFutureSaves() throws IOException {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long queued = gate.reserveAsyncSave();
      IOException cause = new IOException("read failed");
      assertSame(cause, assertThrows(IOException.class,
         () -> gate.loadAndProtectOnFailure("preferences.json", () -> { throw cause; })));
      assertTrue(gate.isSaveSuspended("preferences.json"));
      assertFalse(gate.isSaveSuspended("settings.json"));
      AtomicInteger writes = new AtomicInteger();
      gate.runIfCurrent(queued, () -> writes.addAndGet(100));
      gate.runIfCurrent(gate.reserveAsyncSave(), () -> {
         if (!gate.isSaveSuspended("preferences.json")) writes.addAndGet(10);
         if (!gate.isSaveSuspended("settings.json")) writes.incrementAndGet();
      });
      gate.invalidatePendingAndRun(() -> {
         if (!gate.isSaveSuspended("preferences.json")) writes.addAndGet(10);
         if (!gate.isSaveSuspended("settings.json")) writes.incrementAndGet();
      });
      assertEquals(2, writes.get());
   }

   @Test
   void loadRejectionProtectsSourceAndSuccessfulLoadDoesNotFreezeOtherConfig() throws IOException {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      IllegalArgumentException cause = new IllegalArgumentException("invalid JSON state");
      assertSame(cause, assertThrows(IllegalArgumentException.class,
         () -> gate.loadAndProtectOnFailure("bad.json", () -> { throw cause; })));
      gate.loadAndProtectOnFailure("good.json", () -> {});
      assertTrue(gate.isSaveSuspended("bad.json"));
      assertFalse(gate.isSaveSuspended("good.json"));
      gate.restoreAndProtect("restored.json", () -> {});
      gate.loadAndProtectOnFailure("restored.json", () -> {});
      assertTrue(gate.isSaveSuspended("restored.json"));
   }

   @Test
   void protectionReasonsDescribeRejectionPartialLoadAndRestoration() throws IOException {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      assertNull(gate.getSaveProtection("preferences.json"));
      assertThrows(IOException.class, () -> gate.loadAndProtectOnFailure("preferences.json", () -> {
         throw new IOException("cannot read");
      }));
      gate.protectConfig("hud.json");
      gate.restoreAndProtect("modules.json", () -> {});
      assertEquals(ConfigurationSaveGate.SaveProtection.LOAD_FAILED, gate.getSaveProtection("preferences.json"));
      assertEquals(ConfigurationSaveGate.SaveProtection.PARTIAL_LOAD, gate.getSaveProtection("hud.json"));
      assertEquals(ConfigurationSaveGate.SaveProtection.RESTORED, gate.getSaveProtection("modules.json"));
      assertNull(gate.getSaveProtection("other.json"));
      assertThrows(IOException.class, () -> gate.restoreAndProtect("preferences.json", () -> {
         throw new IOException("restore failed");
      }));
      assertEquals(ConfigurationSaveGate.SaveProtection.LOAD_FAILED, gate.getSaveProtection("preferences.json"));
      gate.restoreAndProtect("preferences.json", () -> {});
      assertEquals(ConfigurationSaveGate.SaveProtection.RESTORED, gate.getSaveProtection("preferences.json"));
      assertTrue(gate.isSaveSuspended("preferences.json"));
   }

   @Test
   void rejectsMissingActions() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      long generation = gate.reserveAsyncSave();

      assertThrows(NullPointerException.class, () -> gate.runIfCurrent(generation, null));
      assertThrows(NullPointerException.class, () -> gate.invalidatePendingAndRun(null));
   }
   @Test
   void explicitProtectionSuspendsOnlyTheNamedConfiguration() {
      ConfigurationSaveGate gate = new ConfigurationSaveGate();
      gate.protectConfig("modules.json");

      assertTrue(gate.isSaveSuspended("modules.json"));
      assertFalse(gate.isSaveSuspended("socials.json"));
   }

}
