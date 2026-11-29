package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigurationBackupManagerTest {
   @TempDir Path temporaryDirectory;

   private ConfigurationBackupManager manager() {
      return new ConfigurationBackupManager(this.temporaryDirectory);
   }

   private Path configPath(String name) {
      return this.temporaryDirectory.resolve(name);
   }

   @Test
   void publishingNewBackupMustNotReplaceExistingTarget() throws IOException {
      Path staged = Files.writeString(this.temporaryDirectory.resolve("staged.tmp"), "incoming");
      Path destination = Files.writeString(this.temporaryDirectory.resolve("existing.bak"), "previous");

      assertThrows(FileAlreadyExistsException.class,
         () -> ConfigurationBackupManager.publishNewBackup(staged, destination));

      assertEquals("previous", Files.readString(destination));
      assertEquals("incoming", Files.readString(staged));
   }

   @Test
   void publishingNewBackupMakesCompleteContentsVisibleAndRemovesStaging() throws IOException {
      Path staged = Files.writeString(this.temporaryDirectory.resolve("staged.tmp"), "{\"state\":42}");
      Path destination = this.temporaryDirectory.resolve("new.bak");

      ConfigurationBackupManager.publishNewBackup(staged, destination);

      assertEquals("{\"state\":42}", Files.readString(destination));
      assertFalse(Files.exists(staged));
   }

   @Test
   void backsUpBeforeSaveAndSkipsIdenticalSnapshots() throws IOException {
      Files.writeString(this.configPath("modules.json"), "{\"modules\":[]}");
      ConfigurationBackupManager manager = this.manager();

      ConfigurationBackupManager.BackupRecord first = manager.backupBeforeSave("modules.json");
      assertNotNull(first);
      assertNull(manager.backupBeforeSave("modules.json"));
      assertEquals(1, manager.listBackups("modules.json").size());
   }

   @Test
   void restoresAValidatedBackupAndPreservesTheLiveFileFirst() throws IOException {
      Path config = this.configPath("modules.json");
      Files.writeString(config, "{\"modules\":[\"old\"]}");
      ConfigurationBackupManager manager = this.manager();
      var original = manager.createBackup("modules.json");

      Files.writeString(config, "{\"modules\":[\"new\"]}");
      manager.restoreBackup("modules.json", original.fileName());

      assertEquals("{\"modules\":[\"old\"]}", Files.readString(config));
      assertEquals(2, manager.listBackups("modules.json").size());
      assertTrue(manager.listBackups("modules.json").stream()
         .anyMatch(backup -> backup.fileName().equals(original.fileName())));
   }

   @Test
   void restoringOldestBackupSucceedsEvenWhenPreservingLiveFilePrunesIt() throws IOException {
      Path config = this.configPath("modules.json");
      ConfigurationBackupManager manager = this.manager();
      ConfigurationBackupManager.BackupRecord oldest = null;
      String original = "{\"revision\":0,\"label\":\"é😀\"}\r\n";
      for (int index = 0; index < ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG; index++) {
         Files.writeString(config, index == 0 ? original : "{\"revision\":" + index + "}");
         var backup = manager.createBackup("modules.json");
         if (index == 0) oldest = backup;
      }
      String live = "{\"revision\":99}";
      Files.writeString(config, live);

      manager.restoreBackup("modules.json", oldest.fileName());

      assertEquals(original, Files.readString(config));
      var retained = manager.listBackups("modules.json");
      assertEquals(ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG, retained.size());
      assertFalse(Files.exists(manager.getBackupDirectory().resolve(oldest.fileName())));
      assertEquals(live, Files.readString(manager.getBackupDirectory().resolve(retained.getFirst().fileName())));
      try (var entries = Files.list(this.temporaryDirectory)) {
         assertFalse(entries.anyMatch(path -> path.getFileName().toString().startsWith(".config-restore-")));
      }
   }

   @Test
   void failedPreservationLeavesLiveConfigurationAndCleansStagedRestore() throws IOException {
      Path config = this.configPath("modules.json");
      Files.writeString(config, "{\"revision\":0}");
      ConfigurationBackupManager manager = this.manager();
      var backup = manager.createBackup("modules.json");
      byte[] oversized = new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES + 1];
      Files.write(config, oversized);

      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", backup.fileName()));
      assertArrayEquals(oversized, Files.readAllBytes(config));
      assertEquals(1, manager.listBackups("modules.json").size());
      try (var entries = Files.list(this.temporaryDirectory)) {
         assertFalse(entries.anyMatch(path -> path.getFileName().toString().startsWith(".config-restore-")));
      }
   }

   @Test
   void retainsOnlyTheNewestFiveManualBackups() throws IOException {
      Path config = this.configPath("modules.json");
      ConfigurationBackupManager manager = this.manager();
      for (int index = 0; index < 8; index++) {
         Files.writeString(config, "{\"revision\":" + index + "}");
         manager.createBackup("modules.json");
      }

      List<ConfigurationBackupManager.BackupRecord> backups = manager.listBackups("modules.json");
      assertEquals(ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG, backups.size());
      assertEquals("{\"revision\":7}", Files.readString(
         manager.getBackupDirectory().resolve(backups.getFirst().fileName())
      ));
   }


   @Test
   void tempCleanupFailureIsSuppressedOntoPrimaryBackupFailure() throws IOException {
      Path nonEmptyDirectory = Files.createDirectory(this.temporaryDirectory.resolve("backup-temp"));
      Files.writeString(nonEmptyDirectory.resolve("child"), "keep");
      IOException primary = new IOException("copy failed");

      assertDoesNotThrow(
         () -> ConfigurationBackupManager.cleanupTemporary(nonEmptyDirectory, primary)
      );

      assertEquals(1, primary.getSuppressed().length);
      assertInstanceOf(java.nio.file.DirectoryNotEmptyException.class, primary.getSuppressed()[0]);
   }

   @Test
   void tempCleanupFailureWithoutPrimaryRemainsVisible() throws IOException {
      Path nonEmptyDirectory = Files.createDirectory(this.temporaryDirectory.resolve("restore-temp"));
      Files.writeString(nonEmptyDirectory.resolve("child"), "keep");

      assertThrows(
         IOException.class,
         () -> ConfigurationBackupManager.cleanupTemporary(nonEmptyDirectory, null)
      );
   }

   @Test
   void rejectsInvalidConfigNamesAndBackupTraversal() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      for (String name : new String[] {"", "..", "../modules.json", "nested/../modules.json", "./modules.json", "nested/modules..json", "modules..json", "modules.txt"}) {
         assertThrows(IllegalArgumentException.class, () -> manager.listBackups(name), name);
      }

      Files.writeString(this.configPath("modules.json"), "{\"modules\":[]}");
      var backup = manager.createBackup("modules.json");
      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", "../" + backup.fileName()));
      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", "other." + backup.fileName()));
   }

   @Test
   void backsUpAndRestoresSafeNestedConfigurations() throws IOException {
      Path presets = this.temporaryDirectory.resolve("presets");
      Files.createDirectory(presets);
      Path config = presets.resolve("auto.json");
      Files.writeString(config, "{\"server\":{\"combat\":\"old\"}}");
      ConfigurationBackupManager manager = this.manager();

      var original = manager.createBackup("presets/auto.json");
      Path nestedBackup = manager.getBackupDirectory().resolve("presets").resolve(original.fileName());
      assertTrue(Files.isRegularFile(nestedBackup));
      assertEquals(1, manager.listBackups("presets/auto.json").size());

      Files.writeString(config, "{\"server\":{\"combat\":\"new\"}}");
      manager.restoreBackup("presets/auto.json", original.fileName());

      assertEquals("{\"server\":{\"combat\":\"old\"}}", Files.readString(config));
      assertEquals(2, manager.listBackups("presets/auto.json").size());
   }

   @Test
   void rejectsSymlinkedNestedConfigurationParents() throws IOException {
      Path external = this.temporaryDirectory.resolveSibling("external-presets");
      Files.createDirectories(external);
      Files.writeString(external.resolve("auto.json"), "{}");
      Path presets = this.temporaryDirectory.resolve("presets");
      try {
         Files.createSymbolicLink(presets, external);
      } catch (UnsupportedOperationException | SecurityException | IOException unsupported) {
         Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
      }

      assertThrows(IOException.class, () -> this.manager().createBackup("presets/auto.json"));
   }

   @Test
   void refusesMalformedOrNonObjectBackupDocuments() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      Path backups = manager.getBackupDirectory();
      Files.createDirectories(backups);
      Files.writeString(backups.resolve("modules.json.0000000000001-deadbeef.bak"), "{");
      Files.writeString(backups.resolve("modules.json.0000000000002-feedface.bak"), "[]");
      Files.writeString(this.configPath("modules.json"), "{\"modules\":[]}");

      assertThrows(IOException.class, () -> manager.restoreBackup(
         "modules.json", "modules.json.0000000000001-deadbeef.bak"
      ));
      assertThrows(IOException.class, () -> manager.restoreBackup(
         "modules.json", "modules.json.0000000000002-feedface.bak"
      ));
   }

   @Test
   void malformedUtf8IsCorruptAndCannotReplaceValidConfiguration() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      Path config = this.configPath("modules.json");
      byte[] malformed = new byte[]{'{', '"', 'x', '"', ':', '"', (byte)0xc3, '"', '}'};
      Files.write(config, malformed);
      assertEquals(ConfigurationBackupManager.ConfigStatus.CORRUPT, manager.inspectConfig("modules.json").status());
      var backup = manager.createBackup("modules.json");
      Files.writeString(config, "{\"valid\":true}");
      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", backup.fileName()));
      assertEquals("{\"valid\":true}", Files.readString(config));
      assertEquals(1, manager.listBackups("modules.json").size());
   }

   @Test
   void boundedBackupsPreserveRawBytesAndDeduplicateWithoutDecoding() throws IOException {
      byte[] raw = {'{', '"', 'x', '"', ':', '"', (byte)0xc3, '"', '}'};
      Path config = Files.write(this.configPath("modules.json"), raw);
      var manager = this.manager();
      var original = manager.backupBeforeSave("modules.json");
      assertNotNull(original);
      assertArrayEquals(raw, Files.readAllBytes(manager.getBackupDirectory().resolve(original.fileName())));
      assertNull(manager.backupBeforeSave("modules.json"));
      assertNotNull(manager.createBackup("modules.json"));
      assertEquals(2, manager.listBackups("modules.json").size());
      assertArrayEquals(raw, Files.readAllBytes(config));
   }

   @Test
   void oversizedSnapshotDoesNotPublishOrPruneExistingBackups() throws IOException {
      Path config = Files.writeString(this.configPath("modules.json"), "{}");
      var manager = this.manager();
      for (int i = 0; i < ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG; i++) {
         manager.createBackup("modules.json");
      }
      var before = manager.listBackups("modules.json");
      Files.write(config, new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES + 1]);
      assertThrows(IOException.class, () -> manager.backupBeforeSave("modules.json"));
      assertThrows(IOException.class, () -> manager.createBackup("modules.json"));
      assertEquals(before, manager.listBackups("modules.json"));
      try (var entries = Files.list(manager.getBackupDirectory())) {
         assertEquals(before.size(), entries.count());
      }
   }

   @Test
   void rejectsOversizedConfigFiles() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      Files.write(this.configPath("modules.json"), new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES + 1]);

      assertThrows(IOException.class, () -> manager.createBackup("modules.json"));
   }

   @Test
   void reportsConfigurationHealthWithoutExposingFileContents() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      Files.writeString(this.configPath("valid.json"), "{\"secret\":\"not-in-report\"}");
      Files.writeString(this.configPath("corrupt.json"), "{");
      Files.write(this.configPath("large.json"),
         new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES + 1]);

      assertEquals(
         ConfigurationBackupManager.ConfigStatus.VALID,
         manager.inspectConfig("valid.json").status()
      );
      assertEquals(
         ConfigurationBackupManager.ConfigStatus.CORRUPT,
         manager.inspectConfig("corrupt.json").status()
      );
      assertEquals(
         ConfigurationBackupManager.ConfigStatus.TOO_LARGE,
         manager.inspectConfig("large.json").status()
      );
      assertEquals(
         ConfigurationBackupManager.ConfigStatus.MISSING,
         manager.inspectConfig("missing.json").status()
      );
      assertFalse(manager.inspectConfig("valid.json").detail().contains("not-in-report"));
   }

   @Test
   void reportsUnsafeConfigNamesAndSymbolicLinks() throws IOException {
      ConfigurationBackupManager manager = this.manager();
      assertEquals(
         ConfigurationBackupManager.ConfigStatus.UNSAFE,
         manager.inspectConfig("../outside.json").status()
      );

      Path target = this.temporaryDirectory.resolve("outside.json");
      Files.writeString(target, "{}");
      Path link = this.configPath("linked.json");
      try {
         Files.createSymbolicLink(link, target);
      } catch (UnsupportedOperationException | SecurityException | IOException unsupported) {
         Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
      }

      assertEquals(
         ConfigurationBackupManager.ConfigStatus.UNSAFE,
         manager.inspectConfig("linked.json").status()
      );
   }

   @Test
   void refusesSymbolicLinksForConfigAndBackupPaths() throws IOException {
      Path external = this.temporaryDirectory.resolveSibling("external-config.json");
      Files.writeString(external, "{\"modules\":[]}");
      Path config = this.configPath("modules.json");
      Path backupDirectory = this.manager().getBackupDirectory();
      try {
         Files.createSymbolicLink(config, external);
      } catch (UnsupportedOperationException | SecurityException | IOException unsupported) {
         Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
      }

      assertThrows(IOException.class, () -> this.manager().backupBeforeSave("modules.json"));
      Files.delete(config);
      Files.createDirectories(backupDirectory);
      Path realBackupDirectory = this.temporaryDirectory.resolve("real-backups");
      Files.move(backupDirectory, realBackupDirectory);
      try {
         Files.createSymbolicLink(backupDirectory, realBackupDirectory);
      } catch (UnsupportedOperationException | SecurityException | IOException unsupported) {
         Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
      }
      assertThrows(IOException.class, () -> this.manager().listBackups("modules.json"));
   }
}
