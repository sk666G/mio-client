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
 * asynchronous generation and runs under the same exclusive gate.</p>
 */
public final class ConfigurationSaveGate {
   public static final long NO_ASYNC_SAVE = -1L;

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

   public synchronized long reserveAsyncSave() {
      if (this.asyncClosed) {
         return NO_ASYNC_SAVE;
      }
      this.asyncPending = true;
      return ++this.generation;
   }

   /**
    * Retire an abandoned reservation without reviving older work or affecting
    * a newer reservation made while the abandoned snapshot was being prepared.
    */
   public synchronized boolean abandonAsyncSave(long reservedGeneration) {
      if (this.asyncClosed || !this.asyncPending || reservedGeneration != this.generation) {
         return false;
      }
      this.asyncPending = false;
      return true;
   }

   /** Consumes a current asynchronous reservation at most once, even if its action fails. */
   public synchronized void runIfCurrent(long reservedGeneration, Runnable action) {
      Objects.requireNonNull(action, "action");
      if (!this.asyncClosed && this.asyncPending && reservedGeneration == this.generation) {
         this.asyncPending = false;
         action.run();
      }
   }

   public synchronized void invalidatePendingAndRun(Runnable action) {
      Objects.requireNonNull(action, "action");
      this.generation++;
      this.asyncPending = false;
      action.run();
   }

   /**
    * Serializes a disk restore against in-flight writes and invalidates queued saves.
    * The successfully restored config stays write-protected until the next client startup;
    * live in-memory config is deliberately not reloaded by the restore command.
    */
   public synchronized void restoreAndProtect(String configName, IoAction restoration) throws IOException {
      Objects.requireNonNull(configName, "configName");
      Objects.requireNonNull(restoration, "restoration");
      this.generation++;
      this.asyncPending = false;
      restoration.run();
      this.protectedConfigs.put(configName, SaveProtection.RESTORED);
   }

   /**
    * Preserve an unreadable or rejected on-disk configuration for recovery.
    * Invalidate older queued snapshots before reading; a failed load must not
    * allow the in-memory defaults to replace the source during this session.
    */
   public synchronized void loadAndProtectOnFailure(String configName, IoAction loading) throws IOException {
      Objects.requireNonNull(configName, "configName");
      Objects.requireNonNull(loading, "loading");
      this.generation++;
      this.asyncPending = false;
      try {
         loading.run();
      } catch (IOException | RuntimeException failure) {
         this.protectedConfigs.put(configName, SaveProtection.LOAD_FAILED);
         throw failure;
      }
   }

   /**
    * Protects a configuration after a successful but partial load. Callers that
    * need to make this atomic with loading should invoke it from the load gate action.
    */
   public synchronized void protectConfig(String configName) {
      Objects.requireNonNull(configName, "configName");
      this.protectedConfigs.put(configName, SaveProtection.PARTIAL_LOAD);
   }

   public synchronized boolean isSaveSuspended(String configName) {
      return this.protectedConfigs.containsKey(configName);
   }

   /** Null means no session protection was established for this identity. */
   public synchronized SaveProtection getSaveProtection(String configName) {
      return this.protectedConfigs.get(configName);
   }

   @FunctionalInterface
   public interface IoAction {
      void run() throws IOException;
   }

   /** Permanently rejects new asynchronous saves and invalidates pending generations. */
   public synchronized void closeAsyncSaves() {
      if (this.asyncClosed) {
         return;
      }
      this.asyncClosed = true;
      this.asyncPending = false;
      this.generation++;
   }
}
