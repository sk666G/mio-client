package dev.schizo.client.config;

import dev.schizo.client.utils.FileUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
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

      Path destination = target.toAbsolutePath().normalize();
      Path parent = destination.getParent();
      if (parent == null || !Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Configuration parent is not a real directory");
      }
      requireSafeDestination(destination);
      Path staged = Files.createTempFile(parent, ".config-save-", ".tmp");
      Throwable primaryFailure = null;
      try {
         // Complete and force the replacement before creating or rotating any backups.
         try (var writer = Files.newBufferedWriter(staged, StandardCharsets.UTF_8,
            StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
            writer.write(serializedJson);
         }
         FileUtils.forceStagedFile(staged);
         try {
            backup.run();
         } catch (IOException | IllegalArgumentException backupFailure) {
            throw new IOException(
               "Refusing to replace configuration because its pre-save backup failed",
               backupFailure
            );
         }
         requireSafeDestination(destination);
         // A non-atomic fallback can leave the destination missing on I/O failure.
         Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException | RuntimeException | Error failure) {
         primaryFailure = failure;
         throw failure;
      } finally {
         ConfigurationBackupManager.cleanupTemporary(staged, primaryFailure);
      }
   }

   private static void requireSafeDestination(Path target) throws IOException {
      if (!Files.isDirectory(target.getParent(), LinkOption.NOFOLLOW_LINKS)
         || (!Files.notExists(target, LinkOption.NOFOLLOW_LINKS)
            && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS))) {
         throw new IOException("Configuration destination is not a safe regular file");
      }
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
