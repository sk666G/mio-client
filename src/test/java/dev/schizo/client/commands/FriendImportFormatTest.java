package dev.schizo.client.commands;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounterException;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FriendImportFormatTest {
   @TempDir Path directory;

   @Test
   void jsonImportUsesBoundedStrictUtf8() throws IOException {
      Path file = directory.resolve("friends.json");
      Files.writeString(file, "[{\"friend-label\":\"Zoë\"}]");
      assertTrue(FriendImportFormat.readJsonFile(file).contains("Zoë"));
      byte[] malformed = {'[', '"', (byte) 0xC3, '"', ']'};
      Files.write(file, malformed);
      assertThrows(IOException.class, () -> FriendImportFormat.readJsonFile(file));
      assertArrayEquals(malformed, Files.readAllBytes(file));
      Files.write(file, new byte[8 * 1024 * 1024 + 1]);
      assertThrows(IOException.class, () -> FriendImportFormat.readJsonFile(file));
   }

   @Test
   void meteorImportReadsValidNbtAndRejectsOversizedInput() throws IOException {
      Path file = directory.resolve("friends.nbt");
      CompoundTag root = new CompoundTag();
      CompoundTag friend = new CompoundTag();
      friend.putString("name", "example");
      ListTag friends = new ListTag();
      friends.add(friend);
      root.put("friends", friends);
      NbtIo.write(root, file);
      ListTag parsed = FriendImportFormat.readMeteorFile(file).getList("friends").orElseThrow();
      assertEquals("example", ((CompoundTag) parsed.get(0)).getStringOr("name", ""));

      Files.write(file, new byte[8 * 1024 * 1024 + 1]);
      assertThrows(IOException.class, () -> FriendImportFormat.readMeteorFile(file));
   }

   @Test
   void meteorImportRejectsDeclaredAllocationBeyondHeapLimit() throws IOException {
      Path file = directory.resolve("friends.nbt");
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (DataOutputStream output = new DataOutputStream(bytes)) {
         output.writeByte(10); // root compound
         output.writeUTF("");
         output.writeByte(11); // int array
         output.writeUTF("friends");
         output.writeInt(16 * 1024 * 1024);
      }
      Files.write(file, bytes.toByteArray());
      assertThrows(NbtAccounterException.class, () -> FriendImportFormat.readMeteorFile(file));
      assertArrayEquals(bytes.toByteArray(), Files.readAllBytes(file));
   }
}
