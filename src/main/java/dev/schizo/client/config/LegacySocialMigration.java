/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.config;

import dev.schizo.client.managers.ConfigurationManager;
import dev.schizo.client.managers.SocialRegistry;
import dev.schizo.client.utils.FileUtils;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class LegacySocialMigration implements ClientAccess {
   private LegacySocialMigration() {
   }

   public static void migrate() throws IOException {
      Path friendsPath = ConfigurationManager.ROOT_DIRECTORY.resolve("friends.json");
      Path socialsPath = ConfigurationManager.ROOT_DIRECTORY.resolve("socials.json");
      if (!Files.notExists(socialsPath, LinkOption.NOFOLLOW_LINKS)) {
         if (!Files.isRegularFile(socialsPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Social migration destination is not a regular file");
         }
         return;
      }
      if (Files.notExists(friendsPath, LinkOption.NOFOLLOW_LINKS)) return;
      if (!Files.isRegularFile(friendsPath, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Legacy friends configuration is not a readable regular file");
      }

      String friendsText = ConfigFileReader.readUtf8(
         friendsPath,
         (int)ConfigurationBackupManager.MAX_CONFIG_BYTES
      );
      List<String> friendNames = parseFriends(friendsText);
      SocialRegistry registry = ClientContext.socialRegistry;
      // Do not touch the live registry until the normal configuration load reads
      // the published file. A failed migration must leave live roles unchanged.
      JsonObject socials = mergeFriends(registry.toJson().getAsJsonObject(), friendNames);
      registry.validateForLoad(socials);
      Gson gson = ClientAccess.gson;
      commitMigration(friendsPath, socialsPath, gson.toJson(socials));
   }

   static void commitMigration(Path friendsPath, Path socialsPath, String serializedSocials) throws IOException {
      Path parent = socialsPath.toAbsolutePath().normalize().getParent();
      if (parent == null || !Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Social migration parent is not a real directory");
      }
      BackedUpConfigWriter.validateUtf8Size(serializedSocials, ConfigurationBackupManager.MAX_CONFIG_BYTES);
      ConfigJson.parseObject(serializedSocials);
      Path staged = Files.createTempFile(parent, ".social-migration-", ".tmp");
      Throwable primaryFailure = null;
      try {
         Files.writeString(staged, serializedSocials, StandardCharsets.UTF_8,
            StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS);
         FileUtils.forceStagedFile(staged);
         // A create-only hard link publishes a complete file, or fails without
         // deleting the legacy source. Do not copy directly into a visible target.
         Files.createLink(socialsPath, staged);
         Files.delete(friendsPath);
      } catch (IOException | RuntimeException | Error failure) {
         primaryFailure = failure;
         throw failure;
      } finally {
         ConfigurationBackupManager.cleanupTemporary(staged, primaryFailure);
      }
   }

   static JsonObject mergeFriends(JsonObject current, List<String> friends) {
      JsonObject detached = current.deepCopy();
      // Keep untouched entries in their original order, then append each legacy
      // name at its last occurrence. The case-insensitive comparator preserves
      // the previous equalsIgnoreCase matching semantics without quadratic scans.
      Map<String, Integer> lastOccurrences = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
      for (int i = 0; i < friends.size(); i++) {
         lastOccurrences.put(friends.get(i), i);
      }
      JsonArray socials = new JsonArray();
      for (JsonElement existing : detached.getAsJsonArray("socials")) {
         String name = existing.getAsJsonObject().get("name").getAsString();
         if (!lastOccurrences.containsKey(name)) socials.add(existing);
      }
      for (int i = 0; i < friends.size(); i++) {
         String name = friends.get(i);
         if (lastOccurrences.get(name) != i) continue;
         JsonObject entry = new JsonObject();
         entry.addProperty("name", name);
         entry.addProperty("role", "friend");
         socials.add(entry);
      }
      detached.add("socials", socials);
      return detached;
   }

   static List<String> parseFriends(String serialized) {
      JsonElement friendsElement = ConfigJson.parseObject(serialized).get("friends");
      if (friendsElement == null || !friendsElement.isJsonArray()) {
         throw new IllegalArgumentException("Legacy friends configuration is missing its friends array");
      }

      JsonArray friends = friendsElement.getAsJsonArray();
      List<String> friendNames = new ArrayList<>(friends.size());
      for (int index = 0; index < friends.size(); index++) {
         JsonElement friend = friends.get(index);
         if (!friend.isJsonPrimitive() || !friend.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Legacy friends entry " + index + " is not a string");
         }
         String name = friend.getAsString();
         if (name.isBlank()) {
            throw new IllegalArgumentException("Legacy friends entry " + index + " is blank");
         }
         friendNames.add(name);
      }
      return List.copyOf(friendNames);
   }
}
