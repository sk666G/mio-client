package dev.schizo.client.config;

import dev.schizo.client.utils.FileUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Prevents replacing live configuration when its required pre-save backup failed. */
public final class BackedUpConfigWriter {
   private BackedUpConfigWriter() {
   }

   @FunctionalInterface
   public interface BackupOperation {
      void run() throws IOException;
   }

   public static void writeAfterBackup(
      Path target,
      String serializedJson,
      BackupOperation backup
   ) throws IOException {
      writeAfterBackup(target, serializedJson, (int)ConfigurationBackupManager.MAX_CONFIG_BYTES, backup);
   }

   /** Enforces the reader's byte limit before any backup or target mutation. */
   public static void writeAfterBackup(
      Path target,
      String serializedJson,
      int maximumBytes,
      BackupOperation backup
   ) throws IOException {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(serializedJson, "serializedJson");
      Objects.requireNonNull(backup, "backup");
      if (maximumBytes < 0 || maximumBytes > ConfigurationBackupManager.MAX_CONFIG_BYTES) {
         throw new IllegalArgumentException("Invalid configuration size limit");
      }
      // Every UTF-16 code unit occupies at least one UTF-8 byte in a valid string.
      if (serializedJson.length() > maximumBytes) {
         throw new IOException("Configuration exceeds the supported size limit");
      }
      // Strict encoding rejects unpaired surrogates rather than silently replacing them.
      var encoded = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(serializedJson));
      if (encoded.remaining() > maximumBytes) {
         throw new IOException("Configuration exceeds the supported size limit");
      }
      byte[] bytes = new byte[encoded.remaining()];
      encoded.get(bytes);

      long maxBytes = ConfigurationBackupManager.MAX_CONFIG_BYTES;
      if (serializedJson.length() > maxBytes || serializedJson.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
         throw new IOException("Configuration exceeds the " + maxBytes + "-byte read limit");
      }

      try {
         backup.run();
      } catch (IOException | IllegalArgumentException backupFailure) {
         throw new IOException(
            "Refusing to replace configuration because its pre-save backup failed",
            backupFailure
         );
      }

      FileUtils.writeBytesAtomically(target, bytes);
   }
}
