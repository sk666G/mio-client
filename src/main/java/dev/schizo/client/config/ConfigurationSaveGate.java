package dev.schizo.client.config;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Orders asynchronous and synchronous configuration writes.
 *
 * <p>An asynchronous save reserves a generation and may write only while that
 * generation is still current. A synchronous save invalidates every pending
 * asynchronous generation and runs under the same exclusive I/O gate.</p>
 *
 * <p>Reservation state is separate from I/O: a producer can reserve a newer
 * snapshot during an already-started async write. Publication remains serialized.
 * Exclusive operations reject reservations until their entire transaction ends.
 * Whenever both locks are needed, acquire ioLock before stateLock.</p>
 */
public final class ConfigurationSaveGate {
   public static final long NO_ASYNC_SAVE = -1L;

   private final Object ioLock = new Object();
   private final Object stateLock = new Object();
   private int exclusiveDepth;
   private long generation;
   private boolean asyncClosed;
   private boolean asyncPending;
   private final Map<String, SaveProtection> protectedConfigs = new HashMap<>();

   /** Why this session must preserve the configuration on disk. */
   public enum SaveProtection {
      RESTORED,
      LOAD_FAILED,
      PARTIAL_LOAD
   }

   public long reserveAsyncSave() {
      synchronized (this.stateLock) {
         if (this.asyncClosed || this.exclusiveDepth != 0) {
            return NO_ASYNC_SAVE;
         }
         this.asyncPending = true;
         return ++this.generation;
      }
   }

   /**
    * Retire an abandoned reservation without reviving older work or affecting
    * a newer reservation made while the abandoned snapshot was being prepared.
    */
   public boolean abandonAsyncSave(long reservedGeneration) {
      synchronized (this.stateLock) {
         if (this.asyncClosed || !this.asyncPending || reservedGeneration != this.generation) {
            return false;
         }
         this.asyncPending = false;
         return true;
      }
   }

   /** Consumes a current asynchronous reservation at most once, even if its action fails. */
   public void runIfCurrent(long reservedGeneration, Runnable action) {
      Objects.requireNonNull(action, "action");
      synchronized (this.ioLock) {
         synchronized (this.stateLock) {
            if (this.asyncClosed || this.exclusiveDepth != 0 || !this.asyncPending
               || reservedGeneration != this.generation) {
               return;
            }
            this.asyncPending = false;
         }
         action.run();
      }
   }

   private void enterExclusive() {
      synchronized (this.stateLock) {
         this.exclusiveDepth++;
         this.generation++;
         this.asyncPending = false;
      }
   }

   private void leaveExclusive() {
      synchronized (this.stateLock) {
         this.exclusiveDepth--;
      }
   }

   public void invalidatePendingAndRun(Runnable action) {
      Objects.requireNonNull(action, "action");
      synchronized (this.ioLock) {
         this.enterExclusive();
         try {
            action.run();
         } finally {
            this.leaveExclusive();
         }
      }
   }

   /**
    * Serializes a disk restore against in-flight writes and invalidates queued saves.
    * The successfully restored config stays write-protected until the next client startup;
    * live in-memory config is deliberately not reloaded by the restore command.
    */
   public void restoreAndProtect(String configName, IoAction restoration) throws IOException {
      Objects.requireNonNull(configName, "configName");
      Objects.requireNonNull(restoration, "restoration");
      synchronized (this.ioLock) {
         this.enterExclusive();
         try {
            restoration.run();
            synchronized (this.stateLock) {
               this.protectedConfigs.put(configName, SaveProtection.RESTORED);
            }
         } finally {
            this.leaveExclusive();
         }
      }
   }

   /**
    * Preserve an unreadable or rejected on-disk configuration for recovery.
    * Invalidate older queued snapshots before reading; a failed load must not
    * allow the in-memory defaults to replace the source during this session.
    */
   public void loadAndProtectOnFailure(String configName, IoAction loading) throws IOException {
      Objects.requireNonNull(configName, "configName");
      Objects.requireNonNull(loading, "loading");
      synchronized (this.ioLock) {
         this.enterExclusive();
         try {
            loading.run();
         } catch (IOException | RuntimeException failure) {
            synchronized (this.stateLock) {
               this.protectedConfigs.put(configName, SaveProtection.LOAD_FAILED);
            }
            throw failure;
         } finally {
            this.leaveExclusive();
         }
      }
   }

   /**
    * Protects a configuration after a successful but partial load. Callers that
    * need to make this atomic with loading should invoke it from the load gate action.
    */
   public void protectConfig(String configName) {
      Objects.requireNonNull(configName, "configName");
      synchronized (this.ioLock) {
         synchronized (this.stateLock) {
            this.protectedConfigs.put(configName, SaveProtection.PARTIAL_LOAD);
         }
      }
   }

   public boolean isSaveSuspended(String configName) {
      return this.getSaveProtection(configName) != null;
   }

   /** Null means no session protection was established for this identity. */
   public SaveProtection getSaveProtection(String configName) {
      synchronized (this.stateLock) {
         return this.protectedConfigs.get(configName);
      }
   }

   @FunctionalInterface
   public interface IoAction {
      void run() throws IOException;
   }

   /** Rejects new async work immediately and waits for in-flight I/O before returning. */
   public void closeAsyncSaves() {
      synchronized (this.stateLock) {
         if (!this.asyncClosed) {
            this.asyncClosed = true;
            this.asyncPending = false;
            this.generation++;
         }
      }
      // Never wait for I/O while holding stateLock.
      synchronized (this.ioLock) {
         // Shutdown barrier.
      }
   }
}
