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
   void customByteLimitRejectsOversizedPayloadBeforeBackup() throws IOException {
      Path target = Files.writeString(this.directory.resolve("benchmark-a.json"), "{}");
      AtomicInteger backups = new AtomicInteger();
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "éé", 3, backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertEquals("{}", Files.readString(target));
      BackedUpConfigWriter.writeAfterBackup(target, "éé", 4, backups::incrementAndGet);
      assertEquals(1, backups.get());
      assertEquals(4, Files.size(target));
      assertEquals("éé", Files.readString(target));
   }

   @Test
   void invalidCustomLimitDoesNotStartBackup() throws IOException {
      Path target = this.directory.resolve("benchmark-b.json");
      AtomicInteger backups = new AtomicInteger();
      assertThrows(IllegalArgumentException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", -1, backups::incrementAndGet));
      assertThrows(IllegalArgumentException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", ConfigurationBackupManager.MAX_CONFIG_BYTES + 1L, backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertFalse(Files.exists(target));
   }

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
   void malformedSurrogatesAreRejectedBeforeBackup() throws IOException {
      Path target = Files.writeString(this.directory.resolve("modules.json"), "{}");
      AtomicInteger backups = new AtomicInteger();
      for (String invalid : new String[] {
         "\uD800", "\uDC00", "\uD800x", "x\uDC00", "\uD800\uD800"
      }) {
         assertThrows(IOException.class, () ->
            BackedUpConfigWriter.writeAfterBackup(target, invalid, backups::incrementAndGet));
      }
      assertEquals(0, backups.get());
      assertEquals("{}", Files.readString(target));
   }

   @Test
   void acceptsExactUtf8LimitWithSupplementaryCharacters() throws IOException {
      Path target = this.directory.resolve("modules.json");
      int limit = (int)ConfigurationBackupManager.MAX_CONFIG_BYTES;
      String json = "{\"x\":\"" + "😀".repeat((limit - 8) / 4) + "\"}";
      AtomicInteger backups = new AtomicInteger();
      BackedUpConfigWriter.writeAfterBackup(target, json, backups::incrementAndGet);
      assertEquals(limit, Files.size(target));
      assertEquals(json, Files.readString(target));
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, json + " ", backups::incrementAndGet));
      assertEquals(1, backups.get());
      assertEquals(limit, Files.size(target));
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
   void replacementStagingEntryIsNotPublishedOrDeleted() throws IOException {
      Path target = Files.writeString(directory.resolve("modules.json"), "{\"original\":true}");
      Path held = directory.resolve("held-original-stage");
      Path[] replacement = new Path[1];

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{\"new\":true}", () -> {
            Path staged;
            try (var entries = Files.list(directory)) {
               staged = entries.filter(path -> path.getFileName().toString().startsWith(".config-save-"))
                  .findFirst().orElseThrow();
            }
            Files.move(staged, held);
            replacement[0] = Files.writeString(staged, "unrelated replacement entry");
         }));

      assertEquals("{\"original\":true}", Files.readString(target));
      assertEquals("{\"new\":true}", Files.readString(held));
      assertNotNull(replacement[0]);
      assertEquals("unrelated replacement entry", Files.readString(replacement[0]));
   }

   @Test
   void changedStagedContentsAreNotPublished() throws IOException {
      Path target = Files.writeString(directory.resolve("modules.json"), "{\"original\":true}");
      Path[] modified = new Path[1];

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", () -> {
            try (var entries = Files.list(directory)) {
               modified[0] = entries.filter(path -> path.getFileName().toString().startsWith(".config-save-"))
                  .findFirst().orElseThrow();
            }
            Files.writeString(modified[0], "unexpected changed contents");
         }));

      assertEquals("{\"original\":true}", Files.readString(target));
      assertNotNull(modified[0]);
      assertEquals("unexpected changed contents", Files.readString(modified[0]));
   }

   @Test
   void swappedParentDoesNotOverwriteReplacementDirectory() throws IOException {
      Path parent = Files.createDirectory(directory.resolve("live"));
      Path oldParent = directory.resolve("moved-live");
      Path target = Files.writeString(parent.resolve("modules.json"), "{\"original\":true}");
      Path[] replacement = new Path[1];

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", () -> {
            String stageName;
            try (var entries = Files.list(parent)) {
               stageName = entries.filter(path -> path.getFileName().toString().startsWith(".config-save-"))
                  .findFirst().orElseThrow().getFileName().toString();
            }
            Files.move(parent, oldParent);
            Files.createDirectory(parent);
            Files.writeString(target, "{\"foreign\":true}");
            replacement[0] = Files.writeString(parent.resolve(stageName), "unrelated entry");
         }));

      assertEquals("{\"original\":true}", Files.readString(oldParent.resolve("modules.json")));
      assertEquals("{\"foreign\":true}", Files.readString(target));
      assertNotNull(replacement[0]);
      assertEquals("unrelated entry", Files.readString(replacement[0]));
   }

   @Test
   void equalLengthStageRewriteWithRestoredTimestampIsRejected() throws IOException {
      Path target = Files.writeString(directory.resolve("modules.json"), "{\"original\":true}");
      Path[] modified = new Path[1];

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{\"x\":1}", () -> {
            try (var entries = Files.list(directory)) {
               modified[0] = entries.filter(path -> path.getFileName().toString().startsWith(".config-save-"))
                  .findFirst().orElseThrow();
            }
            var timestamp = Files.getLastModifiedTime(modified[0]);
            Files.writeString(modified[0], "{\"x\":2}");
            Files.setLastModifiedTime(modified[0], timestamp);
         }));

      assertEquals("{\"original\":true}", Files.readString(target));
      assertNotNull(modified[0]);
      assertEquals("{\"x\":2}", Files.readString(modified[0]));
   }

   @Test
   void concurrentLiveConfigurationUpdateIsPreserved() throws IOException {
      Path target = Files.writeString(directory.resolve("modules.json"), "{}");

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{\"ours\":true}", () ->
            Files.writeString(target, "{\"external\":true}")));

      assertEquals("{\"external\":true}", Files.readString(target));
      try (var entries = Files.list(directory)) {
         assertEquals(1, entries.count(), "Unchanged owned staging file should be removed");
      }
   }

   @Test
   void concurrentlyCreatedDestinationIsNotOverwritten() throws IOException {
      Path target = directory.resolve("new.json");

      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", () ->
            Files.writeString(target, "{\"external\":true}")));

      assertEquals("{\"external\":true}", Files.readString(target));
   }

   @Test
   void initialWriteWorksWhenBackupCheckFindsNoPriorFile() throws Exception {
      Path target = this.directory.resolve("new.json");

      BackedUpConfigWriter.writeAfterBackup(target, "{}", () -> {});

      assertEquals("{}", Files.readString(target));
   }
   @Test
   void unavailableDestinationDoesNotRotateBackups() throws IOException {
      Path blocked = Files.createDirectory(directory.resolve("blocked.json"));
      AtomicInteger backups = new AtomicInteger();
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(blocked, "{}", backups::incrementAndGet));
      assertEquals(0, backups.get());
      assertTrue(Files.isDirectory(blocked));
      try (var entries = Files.list(directory)) {
         assertEquals(1, entries.count());
      }
   }

   @Test
   void repeatedUnicodeSavesAndFailedBackupLeaveNoStagingFiles() throws IOException {
      Path parent = Files.createDirectory(directory.resolve("配置 café"));
      Path target = parent.resolve("settings.json");
      ConfigurationBackupManager manager = new ConfigurationBackupManager(parent);
      for (int i = 0; i < 12; i++) {
         String payload = "{\"revision\":" + i + ",\"name\":\"雪 😀\"}";
         BackedUpConfigWriter.writeAfterBackup(target, payload, () -> manager.backupBeforeSave("settings.json"));
         assertEquals(payload, ConfigFileReader.readUtf8(target, 1024));
      }
      String saved = Files.readString(target);
      assertThrows(IOException.class, () ->
         BackedUpConfigWriter.writeAfterBackup(target, "{}", () -> { throw new IOException("access denied"); }));
      assertEquals(saved, Files.readString(target));
      assertEquals(5, manager.listBackups("settings.json").size());
      try (var entries = Files.list(parent)) {
         assertFalse(entries.anyMatch(path -> path.getFileName().toString().endsWith(".tmp")));
      }
   }
}
