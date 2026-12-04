package dev.schizo.client.config;

import dev.schizo.client.utils.FileUtils;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.NoSuchFileException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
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
      BasicFileAttributes parentIdentity = readDirectory(parent);
      BasicFileAttributes destinationSnapshot = readDestination(destination);
      Path staged = Files.createTempFile(parent, ".config-save-", ".tmp");
      BasicFileAttributes stageIdentity = null;
      BasicFileAttributes stagedSnapshot = null;
      Throwable primaryFailure = null;
      boolean published = false;
      try {
         stageIdentity = readRegularStage(staged);
         // Complete and force the replacement before creating or rotating any backups.
         try (var writer = Files.newBufferedWriter(staged, StandardCharsets.UTF_8,
            StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
            writer.write(serializedJson);
         }
         FileUtils.forceStagedFile(staged);
         stagedSnapshot = readRegularStage(staged);
         if (!sameEntry(stageIdentity, stagedSnapshot)) {
            throw new IOException("Staged configuration changed during preparation");
         }
         try {
            backup.run();
         } catch (IOException | IllegalArgumentException backupFailure) {
            throw new IOException(
               "Refusing to replace configuration because its pre-save backup failed",
               backupFailure
            );
         }
         requireUnchangedParent(parent, parentIdentity);
         requireUnchangedStage(staged, stagedSnapshot, serializedJson);
         requireUnchangedDestination(destination, destinationSnapshot);
         requireSafeDestination(destination);
         // A non-atomic fallback can leave the destination missing on I/O failure.
         Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         published = true;
      } catch (IOException | RuntimeException | Error failure) {
         primaryFailure = failure;
         throw failure;
      } finally {
         if (!published && stageIdentity != null) {
            try {
               requireUnchangedParent(parent, parentIdentity);
               if (!Files.notExists(staged, LinkOption.NOFOLLOW_LINKS)) {
                  BasicFileAttributes current = readRegularStage(staged);
                  if (!sameEntry(stageIdentity, current)
                     || (stagedSnapshot != null && (!sameSnapshot(stagedSnapshot, current)
                        || !matchesStagedText(staged, serializedJson)))) {
                     throw new IOException("Refusing to delete an unexpectedly changed staging entry");
                  }
                  ConfigurationBackupManager.cleanupTemporary(staged, primaryFailure);
               }
            } catch (IOException cleanupFailure) {
               if (primaryFailure == null) throw cleanupFailure;
               if (primaryFailure != cleanupFailure) primaryFailure.addSuppressed(cleanupFailure);
            }
         }
      }
   }

   // Best-effort detection across the backup callback, not an atomic filesystem
   // security boundary. Providers without file keys cannot prove entry identity.
   private static boolean sameEntry(BasicFileAttributes expected, BasicFileAttributes current) {
      Object firstKey = expected.fileKey();
      Object secondKey = current.fileKey();
      if (firstKey != null || secondKey != null) {
         return Objects.equals(firstKey, secondKey);
      }
      return expected.creationTime().equals(current.creationTime());
   }

   private static boolean sameSnapshot(BasicFileAttributes expected, BasicFileAttributes current) {
      return sameEntry(expected, current)
         && expected.size() == current.size()
         && expected.lastModifiedTime().equals(current.lastModifiedTime());
   }

   private static BasicFileAttributes readDirectory(Path path) throws IOException {
      BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      if (!attributes.isDirectory() || attributes.isSymbolicLink()) {
         throw new IOException("Configuration parent is not a real directory");
      }
      return attributes;
   }

   private static BasicFileAttributes readRegularStage(Path path) throws IOException {
      BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
      if (!attributes.isRegularFile() || attributes.isSymbolicLink()) {
         throw new IOException("Staged configuration is not a regular file");
      }
      return attributes;
   }

   private static void requireUnchangedParent(Path parent, BasicFileAttributes expected) throws IOException {
      if (!sameEntry(expected, readDirectory(parent))) {
         throw new IOException("Configuration parent changed during save");
      }
   }

   private static void requireUnchangedStage(Path staged, BasicFileAttributes expected, String serializedJson) throws IOException {
      if (!sameSnapshot(expected, readRegularStage(staged))
         || !matchesStagedText(staged, serializedJson)) {
         throw new IOException("Staged configuration changed during backup");
      }
   }

   // Check the actual bounded contents, not only size and timestamps. A coarse
   // filesystem timestamp can miss an equal-length rewrite during the callback.
   private static boolean matchesStagedText(Path staged, String expected) throws IOException {
      try (var input = Files.newInputStream(staged, LinkOption.NOFOLLOW_LINKS);
           var reader = new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder())) {
         char[] buffer = new char[4096];
         int offset = 0;
         while (offset < expected.length()) {
            int count = reader.read(buffer, 0, Math.min(buffer.length, expected.length() - offset));
            if (count < 0) return false;
            for (int i = 0; i < count; i++) {
               if (buffer[i] != expected.charAt(offset + i)) return false;
            }
            offset += count;
         }
         return reader.read() == -1;
      }
   }

   private static BasicFileAttributes readDestination(Path target) throws IOException {
      try {
         return readRegularStage(target);
      } catch (NoSuchFileException missing) {
         return null;
      }
   }

   private static void requireUnchangedDestination(Path target, BasicFileAttributes expected) throws IOException {
      BasicFileAttributes current = readDestination(target);
      if (expected == null ? current != null : current == null || !sameSnapshot(expected, current)) {
         throw new IOException("Live configuration changed during backup; refusing to overwrite it");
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
