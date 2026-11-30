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
   void restoresOldestBackupEvenWhenPreRestoreBackupPrunesIt() throws IOException {
      Path config = this.configPath("modules.json");
      ConfigurationBackupManager manager = this.manager();
      String oldestContents = "{ \"revision\": 0, \"label\": \"café\" }\n";
      Files.writeString(config, oldestContents);
      var oldest = manager.createBackup("modules.json");
      for (int index = 1; index < ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG; index++) {
         Files.writeString(config, "{\"revision\":" + index + "}");
         manager.createBackup("modules.json");
      }

      String live = "{\"revision\":99}";
      Files.writeString(config, live);
      manager.restoreBackup("modules.json", oldest.fileName());

      assertEquals(oldestContents, Files.readString(config));
      var backups = manager.listBackups("modules.json");
      assertEquals(ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG, backups.size());
      assertEquals(live, Files.readString(manager.getBackupDirectory().resolve(backups.getFirst().fileName())));
      assertFalse(Files.exists(manager.getBackupDirectory().resolve(oldest.fileName())));
   }

   @Test
   void rejectsMalformedUtf8BeforeBackingUpOrChangingLiveConfiguration() throws IOException {
      Path config = this.configPath("modules.json");
      Files.writeString(config, "{\"live\":true}");
      ConfigurationBackupManager manager = this.manager();
      Files.createDirectories(manager.getBackupDirectory());
      String name = "modules.json.0000000000001-deadbeef.bak";
      Files.write(manager.getBackupDirectory().resolve(name),
         new byte[] {'{', '"', 'x', '"', ':', '"', (byte)0xC3, '"', '}'});

      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", name));
      assertEquals("{\"live\":true}", Files.readString(config));
      assertEquals(1, manager.listBackups("modules.json").size());
   }

   @Test
   void retainsLiveConfigurationAndCleansStagingWhenPreRestoreBackupFails() throws IOException {
      Path config = this.configPath("modules.json");
      Files.writeString(config, "{\"revision\":0}");
      ConfigurationBackupManager manager = this.manager();
      var original = manager.createBackup("modules.json");
      byte[] oversized = new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES + 1];
      Files.write(config, oversized);

      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", original.fileName()));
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
   void bothBackupPathsPreserveRawBytesAndOnlyAutomaticBackupsDeduplicate() throws IOException {
      var manager = this.manager();
      Path config = this.configPath("modules.json");
      byte[] original = new byte[] {'{', (byte)0xC3, '}'};
      Files.write(config, original);
      var first = manager.backupBeforeSave("modules.json");
      assertArrayEquals(original, Files.readAllBytes(manager.getBackupDirectory().resolve(first.fileName())));
      assertNull(manager.backupBeforeSave("modules.json"));
      var manual = manager.createBackup("modules.json");
      assertArrayEquals(original, Files.readAllBytes(manager.getBackupDirectory().resolve(manual.fileName())));
      byte[] changed = new byte[] {'{', (byte)0xFF, '}'};
      Files.write(config, changed);
      var second = manager.backupBeforeSave("modules.json");
      assertNotNull(second);
      assertArrayEquals(changed, Files.readAllBytes(manager.getBackupDirectory().resolve(second.fileName())));
      assertEquals(3, manager.listBackups("modules.json").size());
   }

   @Test
   void acceptsExactByteLimitAndRejectsLargerSnapshotsWithoutPublishing() throws IOException {
      var manager = this.manager();
      Path config = this.configPath("modules.json");
      byte[] maximum = new byte[(int)ConfigurationBackupManager.MAX_CONFIG_BYTES];
      maximum[maximum.length - 1] = 42;
      Files.write(config, maximum);
      var first = manager.createBackup("modules.json");
      assertEquals(maximum.length, first.sizeBytes());
      assertArrayEquals(maximum, Files.readAllBytes(manager.getBackupDirectory().resolve(first.fileName())));
      Files.write(config, new byte[] {1}, java.nio.file.StandardOpenOption.APPEND);
      assertThrows(IOException.class, () -> manager.createBackup("modules.json"));
      assertThrows(IOException.class, () -> manager.backupBeforeSave("modules.json"));
      assertEquals(1, manager.listBackups("modules.json").size());
      try (var entries = Files.list(manager.getBackupDirectory())) {
         assertFalse(entries.anyMatch(path -> path.getFileName().toString().endsWith(".tmp")));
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
   void reportsMalformedUtf8AsCorruptRatherThanValidJson() throws IOException {
      var manager = this.manager();
      Path config = this.configPath("invalid-encoding.json");
      Files.write(config, new byte[] {'{', '"', 'x', '"', ':', '"', (byte)0xC3, '"', '}'});
      var diagnostic = manager.inspectConfig("invalid-encoding.json");
      assertEquals(ConfigurationBackupManager.ConfigStatus.CORRUPT, diagnostic.status());
      assertEquals("Invalid UTF-8", diagnostic.detail());
      assertThrows(IOException.class, () -> ConfigFileReader.readUtf8(config,
         (int)ConfigurationBackupManager.MAX_CONFIG_BYTES));
   }

   @Test
   void rejectsTimestampBeyondFilenameRangeWithoutChangingExistingFiles() throws IOException {
      var manager = this.manager();
      Path directory = Files.createDirectories(manager.getBackupDirectory());
      Path existing = Files.writeString(directory.resolve("modules.json.9999999999999-deadbeef.bak"),
         "{\"revision\":1}");
      Path live = Files.writeString(this.configPath("modules.json"), "{\"revision\":2}");
      IOException failure = assertThrows(IOException.class, () -> manager.createBackup("modules.json"));
      assertTrue(failure.getMessage().contains("timestamp"));
      assertEquals("{\"revision\":1}", Files.readString(existing));
      assertEquals("{\"revision\":2}", Files.readString(live));
      assertEquals(1, manager.listBackups("modules.json").size());
      try (var entries = Files.list(directory)) {
         assertEquals(1, entries.count());
      }
      Files.delete(existing);
      var recovered = manager.createBackup("modules.json");
      assertEquals(recovered, manager.listBackups("modules.json").getFirst());
   }

   @Test
   void futureDatedBackupCannotExhaustTimestampRangeForUnrelatedConfig() throws IOException {
      var manager = this.manager();
      Path directory = Files.createDirectories(manager.getBackupDirectory());
      Files.writeString(directory.resolve("modules.json.9999999999998-deadbeef.bak"), "{}");
      Files.writeString(this.configPath("modules.json"), "{\"revision\":2}");
      Files.writeString(this.configPath("settings.json"), "{\"revision\":3}");

      assertEquals(9_999_999_999_999L, manager.createBackup("modules.json").createdAtMillis());
      assertThrows(IOException.class, () -> manager.createBackup("modules.json"));
      var independent = manager.createBackup("settings.json");
      assertTrue(independent.createdAtMillis() < 9_999_999_999_999L);
      assertEquals(independent, manager.listBackups("settings.json").getFirst());
      assertEquals(2, manager.listBackups("modules.json").size());
   }

   @Test
   void ordersBackupsByEmbeddedTimestampEvenWithRepeatedJsonSegments() throws IOException {
      var manager = this.manager();
      String name = "settings.json.extra.json";
      Path directory = Files.createDirectories(manager.getBackupDirectory());
      Path older = Files.writeString(directory.resolve(name + ".1700000000000-deadbeef.bak"), "{}");
      Path newer = Files.writeString(directory.resolve(name + ".1700000000001-feedface.bak"), "{}");
      Files.setLastModifiedTime(older, java.nio.file.attribute.FileTime.fromMillis(200000L));
      Files.setLastModifiedTime(newer, java.nio.file.attribute.FileTime.fromMillis(100000L));

      var records = manager.listBackups(name);
      assertEquals(2, records.size());
      assertEquals(newer.getFileName().toString(), records.getFirst().fileName());
      assertEquals(1700000000001L, records.getFirst().createdAtMillis());
      assertEquals(1700000000000L, records.getLast().createdAtMillis());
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
   void listingAndClearingCannotTraverseASymlinkedConfigurationRoot() throws IOException {
      Path realRoot = Files.createDirectory(this.temporaryDirectory.resolve("real-root"));
      Path backups = Files.createDirectory(realRoot.resolve("backups"));
      Path existing = Files.writeString(backups.resolve("modules.json.1700000000000-deadbeef.bak"), "{}");
      Path link = this.temporaryDirectory.resolve("linked-root");
      try {
         Files.createSymbolicLink(link, realRoot);
      } catch (UnsupportedOperationException | SecurityException | IOException unsupported) {
         Assumptions.assumeTrue(false, "Symbolic links are unavailable on this platform");
      }
      var manager = new ConfigurationBackupManager(link);
      assertThrows(IOException.class, () -> manager.listBackups("modules.json"));
      assertThrows(IOException.class, () -> manager.clearBackups("modules.json"));
      assertEquals("{}", Files.readString(existing));
   }

   @Test
   void missingConfigurationRootStillHasNoBackups() throws IOException {
      var manager = new ConfigurationBackupManager(this.temporaryDirectory.resolve("not-created"));
      assertTrue(manager.listBackups("modules.json").isEmpty());
      assertEquals(0, manager.clearBackups("modules.json"));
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
