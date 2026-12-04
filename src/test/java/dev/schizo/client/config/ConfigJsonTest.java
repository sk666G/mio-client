package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigJsonTest {
   @TempDir Path directory;

   @Test
   void rejectsAmbiguousAndMalformedDocuments() {
      for (String invalid : new String[] {
         "", "null", "[]", "{unquoted:1}", "{'x':1}", "{\"x\":NaN}",
         "{\"x\":01}", "{\"x\":1,}", "{/* comment */\"x\":1}", "{} {}",
         "{\"x\":1,\"x\":2}", "{\"x\":{\"a\":null,\"a\":1}}",
         "{\"x\":\"\\uD800\"}", "{\"\\uDC00\":1}",
         "{\"x\":" + "[".repeat(130) + "0" + "]".repeat(130) + "}"
      }) {
         assertThrows(IllegalArgumentException.class, () -> ConfigJson.parseObject(invalid), invalid);
      }
   }

   @Test
   void preservesUnicodeAndNumericTypesAcrossRoundTrips() {
      var original = ConfigJson.parseObject("{\"name\":\"雪 café 😀\",\"n\":123456789012345678901234567890,\"negative\":-0.0,\"a\":[true,null,{\"x\":1.25e-10}]}");
      assertEquals("雪 café 😀", original.get("name").getAsString());
      assertEquals("123456789012345678901234567890", original.get("n").getAsString());
      assertEquals("-0.0", original.get("negative").getAsString());
      assertEquals(original, ConfigJson.parseObject(original.toString()));
   }

   @Test
   void invalidImportCannotReachLiveState() {
      String encoded = Base64.getEncoder().encodeToString(
         "{\"m\":\"Example\",\"setting\":1,\"setting\":2}".getBytes(StandardCharsets.UTF_8));
      assertThrows(IllegalArgumentException.class, () -> ModulePresetCodec.decodePayload(encoded, 1024));
   }

   @Test
   void repeatedCorruptBackupsCannotEvictLastRestorableSnapshot() throws IOException {
      Path root = Files.createDirectory(directory.resolve("配置 café"));
      Path live = Files.writeString(root.resolve("modules.json"), "{\"name\":\"雪\"}");
      ConfigurationBackupManager manager = new ConfigurationBackupManager(root);
      var valid = manager.createBackup("modules.json");
      for (int i = 0; i < 12; i++) {
         Files.writeString(live, "{broken:" + i + "}");
         manager.createBackup("modules.json");
      }
      assertEquals(ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG, manager.listBackups("modules.json").size());
      assertTrue(manager.listBackups("modules.json").contains(valid));
      var corrupt = manager.listBackups("modules.json").getFirst();
      String originalCorrupt = Files.readString(live);
      assertEquals(ConfigurationBackupManager.ConfigStatus.CORRUPT, manager.inspectConfig("modules.json").status());
      assertThrows(IOException.class, () -> manager.restoreBackup("modules.json", corrupt.fileName()));
      assertEquals(originalCorrupt, Files.readString(live));
      manager.restoreBackup("modules.json", valid.fileName());
      assertEquals("{\"name\":\"雪\"}", Files.readString(live));
   }

   @Test
   void missingFileNeedsNoBackupButInvalidParentDoes() throws IOException {
      ConfigurationBackupManager manager = new ConfigurationBackupManager(directory);
      assertNull(manager.backupBeforeSave("missing/file.json"));
      Files.writeString(directory.resolve("blocked"), "not a directory");
      assertThrows(IOException.class, () -> manager.backupBeforeSave("blocked/file.json"));
   }
}
