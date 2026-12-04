package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacySocialMigrationTest {
   @TempDir Path directory;
   @Test
   void parsesValidFriendsWithoutChangingTheirSpelling() {
      assertEquals(
         List.of("Alice", "Example_123", "Friend Name"),
         LegacySocialMigration.parseFriends("{\"friends\":[\"Alice\",\"Example_123\",\"Friend Name\"]}")
      );
   }

   @Test
   void acceptsAnEmptyFriendsArray() {
      assertEquals(List.of(), LegacySocialMigration.parseFriends("{\"friends\":[]}"));
   }

   @Test
   void rejectsNonObjectJson() {
      assertThrows(IllegalArgumentException.class,
         () -> LegacySocialMigration.parseFriends("[\"Alice\"]"));
   }

   @Test
   void rejectsMissingOrNonArrayFriendsMember() {
      assertThrows(IllegalArgumentException.class, () -> LegacySocialMigration.parseFriends("{}"));
      assertThrows(IllegalArgumentException.class,
         () -> LegacySocialMigration.parseFriends("{\"friends\":\"Alice\"}"));
   }

   @Test
   void rejectsNonStringEntriesBeforeReturningAnyNames() {
      assertThrows(IllegalArgumentException.class,
         () -> LegacySocialMigration.parseFriends("{\"friends\":[\"Alice\",42]}"));
   }

   @Test
   void rejectsBlankNames() {
      assertThrows(IllegalArgumentException.class,
         () -> LegacySocialMigration.parseFriends("{\"friends\":[\"Alice\",\" \" ]}"));
   }
   @Test
   void buildsDetachedMigrationWithoutMutatingExistingRoles() {
      var original = ConfigJson.parseObject("{\"socials\":[{\"name\":\"Alice\",\"role\":\"enemy\"},{\"name\":\"Bob\",\"role\":\"friend\"}]}");
      var before = original.deepCopy();
      var migrated = LegacySocialMigration.mergeFriends(original, List.of("ALICE", "雪", "alice"));
      assertEquals(before, original);
      var entries = migrated.getAsJsonArray("socials");
      assertEquals(3, entries.size());
      assertEquals("Bob", entries.get(0).getAsJsonObject().get("name").getAsString());
      assertEquals("alice", entries.get(2).getAsJsonObject().get("name").getAsString());
      assertEquals("friend", entries.get(2).getAsJsonObject().get("role").getAsString());
   }

   @Test
   void oversizedMultibyteMigrationPreservesLegacyFile() throws IOException {
      Path legacy = Files.writeString(directory.resolve("friends.json"), "{\"friends\":[\"Alice\"]}");
      Path target = directory.resolve("socials.json");
      String oversized = "{\"socials\":[{\"name\":\""
         + "é".repeat((int) ConfigurationBackupManager.MAX_CONFIG_BYTES / 2)
         + "\",\"role\":\"friend\"}]}";

      assertThrows(IOException.class, () -> LegacySocialMigration.commitMigration(legacy, target, oversized));
      assertEquals("{\"friends\":[\"Alice\"]}", Files.readString(legacy));
      assertFalse(Files.exists(target));
      try (var entries = Files.list(directory)) {
         assertEquals(1, entries.count());
      }
   }

   @Test
   void migrationNeverReplacesExistingSocialConfiguration() throws IOException {
      Path legacy = Files.writeString(directory.resolve("friends.json"), "{\"friends\":[\"Alice\"]}");
      Path target = Files.writeString(directory.resolve("socials.json"), "{\"socials\":[]}");
      assertThrows(IOException.class, () -> LegacySocialMigration.commitMigration(
         legacy, target, "{\"socials\":[{\"name\":\"Alice\",\"role\":\"friend\"}]}"));
      assertEquals("{\"friends\":[\"Alice\"]}", Files.readString(legacy));
      assertEquals("{\"socials\":[]}", Files.readString(target));
      try (var entries = Files.list(directory)) {
         assertEquals(2, entries.count());
      }
   }

   @Test
   void mergeRetainsUntouchedOrderAndAppendsLastCaseInsensitiveOccurrences() {
      var original = ConfigJson.parseObject("{\"socials\":[{\"name\":\"KEEP\",\"role\":\"enemy\"},"
         + "{\"name\":\"Alice\",\"role\":\"enemy\"},{\"name\":\"keep\",\"role\":\"friend\"}]}");
      var before = original.deepCopy();
      var merged = LegacySocialMigration.mergeFriends(original, List.of("alice", "É", "Bob", "ALICE", "é"));
      var expected = ConfigJson.parseObject("{\"socials\":[{\"name\":\"KEEP\",\"role\":\"enemy\"},"
         + "{\"name\":\"keep\",\"role\":\"friend\"},{\"name\":\"Bob\",\"role\":\"friend\"},"
         + "{\"name\":\"ALICE\",\"role\":\"friend\"},{\"name\":\"é\",\"role\":\"friend\"}]}");
      assertEquals(expected, merged);
      assertEquals(before, original);
   }

}
