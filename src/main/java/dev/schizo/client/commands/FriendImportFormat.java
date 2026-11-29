/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.commands;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.config.ConfigFileReader;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;

public enum FriendImportFormat {
   FUTURE("Future") {
      @Override
      public List<String> readFriendNames() throws IOException {
         String path = System.getProperty("user.home");
         String separator = File.separator;
         if (!path.endsWith(separator)) {
            path += File.separator;
         }
         path += "Future%sfriends.json".formatted(File.separator);
         File file = new File(path);
         if (!file.exists() || !file.isFile()) {
            throw new FileNotFoundException();
         }
         String json = readJsonFile(file.toPath());
         if (json.isEmpty()) {
            return Collections.emptyList();
         }
         List<String> names = new ArrayList<>();
         Gson parser = ClientAccess.gson;
         JsonArray entries = parser.fromJson(json, JsonArray.class);
         for (int index = 0; index < entries.size(); index++) {
            JsonObject entry = entries.get(index).getAsJsonObject();
            if (entry.has("friend-label")) {
               String name = entry.get("friend-label").getAsString();
               if (!names.contains(name)) {
                  names.add(name);
               }
            }
         }
         return names;
      }
   },
   RUSHERHACK("RusherHack") {
      @Override
      public List<String> readFriendNames() throws IOException {
         File file = new File("rusherhack" + File.separator + "config" + File.separator + "relations.json");
         if (!file.exists() || !file.isFile()) {
            throw new FileNotFoundException();
         }
         String json = readJsonFile(file.toPath());
         if (json.isEmpty()) {
            return Collections.emptyList();
         }
         List<String> names = new ArrayList<>();
         Gson parser = ClientAccess.gson;
         JsonArray entries = parser.fromJson(json, JsonArray.class);
         for (int index = 0; index < entries.size(); index++) {
            JsonObject entry = entries.get(index).getAsJsonObject();
            if (entry.has("username") && entry.has("state")) {
               String name = entry.get("username").getAsString();
               String state = entry.get("state").getAsString();
               if ("FRIEND".equalsIgnoreCase(state) && !names.contains(name)) {
                  names.add(name);
               }
            }
         }
         return names;
      }
   },
   METEOR("Meteor") {
      @Override
      public List<String> readFriendNames() throws IOException {
         File file = new File("meteor-client" + File.separator + "friends.nbt");
         if (!file.exists() || !file.isFile() || file.length() == 0L) {
            throw new FileNotFoundException();
         }
         List<String> names = new ArrayList<>();
         Path path = file.toPath();
         CompoundTag root = readMeteorFile(path);
         Optional<ListTag> storedTags = root.getList("friends");
         Consumer<ListTag> visitor = tags -> {
            for (Tag tag : tags) {
               CompoundTag friend = (CompoundTag)tag;
               if (friend.contains("name")) {
                  String name = friend.getStringOr("name", "");
                  if (!names.contains(name)) {
                     names.add(name);
                  }
               }
            }
         };
         storedTags.ifPresent(visitor);
         return names;
      }
   };

   private final String displayName;

   private static final int MAX_IMPORT_BYTES = 8 * 1024 * 1024;
   private static final long MAX_NBT_HEAP_BYTES = 32L * 1024 * 1024;

   static String readJsonFile(Path path) throws IOException {
      return ConfigFileReader.readUtf8(path, MAX_IMPORT_BYTES);
   }

   static CompoundTag readMeteorFile(Path path) throws IOException {
      byte[] bytes = ConfigFileReader.readBytes(path, MAX_IMPORT_BYTES);
      try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes))) {
         return NbtIo.read(input, NbtAccounter.create(MAX_NBT_HEAP_BYTES));
      }
   }

   public List<String> readFriendNames() throws IOException {
      return Collections.emptyList();
   }

   public String getDisplayName() {
      return this.displayName;
   }

   FriendImportFormat(String displayName) {
      this.displayName = displayName;
   }
}
