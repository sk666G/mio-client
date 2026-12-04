package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exercises the actual storage pipeline repeatedly, including retention and recovery. */
class TitanConfigurationStressTest {
   @TempDir Path root;

   @Test
   void repeatedSavesRestoresAndRejectedBackupsPreserveExactHistory() throws IOException {
      String name = "modules.json";
      Path target = root.resolve(name);
      ConfigurationBackupManager manager = new ConfigurationBackupManager(root);
      Deque<JsonObject> history = new ArrayDeque<>();
      JsonObject live = payload(0);
      BackedUpConfigWriter.writeAfterBackup(target, live.toString(), () -> manager.backupBeforeSave(name));
      for (int revision = 1; revision <= 48; revision++) {
         JsonObject desired = payload(revision);
         JsonObject before = live;
         if (revision % 4 == 0) {
            var previousRecords = manager.listBackups(name);
            assertThrows(IOException.class, () -> BackedUpConfigWriter.writeAfterBackup(
               target, desired.toString(), () -> { throw new IOException("injected backup failure"); }));
            assertEquals(before, read(target));
            assertEquals(previousRecords, manager.listBackups(name));
         }
         BackedUpConfigWriter.writeAfterBackup(target, desired.toString(), () -> manager.backupBeforeSave(name));
         remember(history, before);
         live = desired;
         assertEquals(live, read(target));
         assertHistory(manager, name, history);

         if (revision % 6 == 0) {
            var records = manager.listBackups(name);
            JsonObject restored = history.getLast();
            manager.restoreBackup(name, records.getLast().fileName());
            remember(history, live);
            live = restored;
            assertEquals(live, read(target), "restore at revision " + revision);
            assertHistory(manager, name, history);
         }
      }
      assertEquals(ConfigurationBackupManager.ConfigStatus.VALID, manager.inspectConfig(name).status());
      try (var paths = Files.walk(root)) {
         assertFalse(paths.anyMatch(path -> path.getFileName().toString().endsWith(".tmp")),
            "staging files leaked after completed operations");
      }
   }

   private static void remember(Deque<JsonObject> history, JsonObject state) {
      if (!state.equals(history.peekFirst())) {
         history.addFirst(state);
         if (history.size() > ConfigurationBackupManager.MAX_BACKUPS_PER_CONFIG) history.removeLast();
      }
   }

   private static void assertHistory(ConfigurationBackupManager manager, String name,
         Deque<JsonObject> expected) throws IOException {
      var records = manager.listBackups(name);
      assertEquals(expected.size(), records.size());
      var actual = new ArrayList<JsonObject>();
      for (var record : records) {
         actual.add(read(manager.getBackupDirectory().resolve(record.fileName())));
      }
      assertEquals(new ArrayList<>(expected), actual, "newest-first backup contents");
   }

   private static JsonObject read(Path path) throws IOException {
      return JsonParser.parseString(ConfigFileReader.readUtf8(path, 8192)).getAsJsonObject();
   }

   private static JsonObject payload(int revision) {
      JsonObject value = new JsonObject();
      value.addProperty("revision", revision);
      value.addProperty("label", "profile-é-😀-" + revision);
      value.addProperty("enabled", revision % 2 == 0);
      return value;
   }
}
