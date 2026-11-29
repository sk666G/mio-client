package dev.schizo.client.config;

import dev.schizo.client.utils.FileUtils;
import java.io.IOException;
import java.nio.file.Path;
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
      writeAfterBackup(target, serializedJson, ConfigurationBackupManager.MAX_CONFIG_BYTES, backup);
   }

   /** Enforces the corresponding reader's byte limit before rotating backups. */
   public static void writeAfterBackup(
      Path target,
      String serializedJson,
      long maximumBytes,
      BackupOperation backup
   ) throws IOException {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(serializedJson, "serializedJson");
      Objects.requireNonNull(backup, "backup");

      if (maximumBytes < 0 || maximumBytes > ConfigurationBackupManager.MAX_CONFIG_BYTES) {
         throw new IllegalArgumentException("Invalid configuration size limit");
      }
      validateUtf8Size(serializedJson, maximumBytes);

      try {
         backup.run();
      } catch (IOException | IllegalArgumentException backupFailure) {
         throw new IOException(
            "Refusing to replace configuration because its pre-save backup failed",
            backupFailure
         );
      }

      FileUtils.writeUtf8Atomically(target, serializedJson);
   }

   // Validate exactly what the strict UTF-8 writer will encode, without allocating a second
   // complete byte array or rotating backups for an invalid payload.
   private static void validateUtf8Size(String text, long limit) throws IOException {
      if (text.length() > limit) {
         throw new IOException("Configuration exceeds the " + limit + "-byte read limit");
      }
      long bytes = 0;
      for (int i = 0; i < text.length(); i++) {
         char ch = text.charAt(i);
         if (Character.isHighSurrogate(ch)) {
            if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
               throw new IOException("Configuration contains malformed UTF-16");
            }
            i++;
            bytes += 4;
         } else if (Character.isLowSurrogate(ch)) {
            throw new IOException("Configuration contains malformed UTF-16");
         } else {
            bytes += ch <= 0x7F ? 1 : ch <= 0x7FF ? 2 : 3;
         }
         if (bytes > limit) {
            throw new IOException("Configuration exceeds the " + limit + "-byte read limit");
         }
      }
   }
}
