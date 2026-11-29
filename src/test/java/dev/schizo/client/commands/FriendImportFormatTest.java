package dev.schizo.client.commands;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
}
