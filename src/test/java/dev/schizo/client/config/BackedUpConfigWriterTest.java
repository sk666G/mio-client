package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackedUpConfigWriterTest {
   @TempDir
   Path directory;

   @Test
   void oversizedUtf8OutputPreservesConfigurationWithoutStartingBackup() throws Exception {
      Path target = Files.writeString(this.directory.resolve("modules.json"), "{}");
      String oversized = "{\"text\":\"" + "é".repeat((int)ConfigurationBackupManager.MAX_CONFIG_BYTES / 2) + "\"}";
      AtomicInteger backups = new AtomicInteger();

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, oversized, backups::incrementAndGet));

      assertEquals(0, backups.get());
      assertEquals("{}", Files.readString(target));
   }

   @Test
   void failedBackupPreservesExistingConfiguration() throws Exception {
      Path target = Files.writeString(this.directory.resolve("modules.json"), "{\"original\":true}");

      IOException failure = assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(
            target,
            "{\"replacement\":true}",
            () -> { throw new IOException("backup directory is unsafe"); }
         )
      );

      assertTrue(failure.getMessage().contains("pre-save backup failed"));
      assertEquals("{\"original\":true}", Files.readString(target));
   }

   @Test
   void invalidBackupNameAlsoPreservesExistingConfiguration() throws Exception {
      Path target = Files.writeString(this.directory.resolve("socials.json"), "{\"original\":true}");

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(
            target,
            "{\"replacement\":true}",
            () -> { throw new IllegalArgumentException("invalid backup path"); }
         )
      );

      assertEquals("{\"original\":true}", Files.readString(target));
   }

   @Test
   void successfulBackupReadsOldContentsBeforeWritingNewConfiguration() throws Exception {
      Path target = Files.writeString(this.directory.resolve("waypoints.json"), "{\"revision\":1}");
      Path backup = this.directory.resolve("saved-original.json");
      AtomicInteger backups = new AtomicInteger();

      BackedUpConfigWriter.writeAfterBackup(
         target,
         "{\"revision\":2}",
         () -> {
            backups.incrementAndGet();
            Files.copy(target, backup);
         }
      );

      assertEquals(1, backups.get());
      assertEquals("{\"revision\":1}", Files.readString(backup));
      assertEquals("{\"revision\":2}", Files.readString(target));
   }

   @Test
   void rejectsOversizedConfigurationBeforeBackupOrReplacement() throws Exception {
      Path target = Files.writeString(this.directory.resolve("modules.json"), "{}");
      AtomicInteger backups = new AtomicInteger();
      String oversized = "{\"value\":\"" + "x".repeat((int)ConfigurationBackupManager.MAX_CONFIG_BYTES) + "\"}";
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, oversized, backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertEquals("{}", Files.readString(target));
      Path absent = this.directory.resolve("absent.json");
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(absent, oversized, backups::incrementAndGet));
      assertFalse(Files.exists(absent));
      assertEquals(0, backups.get());
   }

   @Test
   void byteLimitIncludesMultibyteCharactersAndAcceptsExactBoundary() throws Exception {
      Path target = this.directory.resolve("unicode.json");
      String json = "{\"value\":\"é😀\"}";
      int bytes = json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
      AtomicInteger backups = new AtomicInteger();
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, json, bytes - 1, backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertFalse(Files.exists(target));
      BackedUpConfigWriter.writeAfterBackup(target, json, bytes, backups::incrementAndGet);
      assertEquals(1, backups.get());
      assertEquals(bytes, Files.size(target));
      assertEquals(json, ConfigFileReader.readUtf8(target, bytes));
   }

   @Test
   void rejectsUnpairedSurrogatesBeforeBackup() throws Exception {
      Path target = Files.writeString(this.directory.resolve("invalid.json"), "{}");
      AtomicInteger backups = new AtomicInteger();
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{\"value\":\"" + (char)0xd800 + "\"}", backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertEquals("{}", Files.readString(target));
   }

   @Test
   void initialWriteWorksWhenBackupCheckFindsNoPriorFile() throws Exception {
      Path target = this.directory.resolve("new.json");

      BackedUpConfigWriter.writeAfterBackup(target, "{}", () -> {});

      assertEquals("{}", Files.readString(target));
   }
}
