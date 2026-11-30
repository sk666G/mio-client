package dev.schizo.client.utils;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileUtilsTest {
   @TempDir Path temporaryDirectory;

   @Test
   void atomicallyReplacesUtf8Content() throws IOException {
      Path target = temporaryDirectory.resolve("settings.json");
      Files.writeString(target, "old");
      FileUtils.writeUtf8Atomically(target, "schizo ✓");
      assertEquals("schizo ✓", Files.readString(target));
      try (var files = Files.list(temporaryDirectory)) {
         assertEquals(1L, files.count());
      }
   }


   @Test
   void atomicallyReplacesBinaryContentWithoutLeavingStage() throws IOException {
      Path target = temporaryDirectory.resolve("binary.dat");
      Files.write(target, new byte[] {1, 2, 3, 4, 5});
      byte[] replacement = {0, -1, 42};
      FileUtils.writeBytesAtomically(target, replacement);
      assertArrayEquals(replacement, Files.readAllBytes(target));
      try (var files = Files.list(temporaryDirectory)) {
         assertEquals(1L, files.count());
      }
   }

   @Test
   void malformedUtf16DoesNotReplaceValidUtf8OrLeaveStage() throws IOException {
      Path target = temporaryDirectory.resolve("settings.json");
      Files.writeString(target, "previous");
      assertThrows(IOException.class, () -> FileUtils.writeUtf8Atomically(target, "invalid " + (char)0xD800));
      assertEquals("previous", Files.readString(target));
      try (var files = Files.list(temporaryDirectory)) {
         assertEquals(1L, files.count());
      }
   }

   @Test
   void forcingStagePreservesBytesAndDoesNotCreateMissingFile() throws IOException {
      Path stage = Files.write(temporaryDirectory.resolve("stage.tmp"), new byte[] {7, 8, 9});
      FileUtils.forceStagedFile(stage);
      assertArrayEquals(new byte[] {7, 8, 9}, Files.readAllBytes(stage));
      Path missing = temporaryDirectory.resolve("missing.tmp");
      assertThrows(IOException.class, () -> FileUtils.forceStagedFile(missing));
      assertFalse(Files.exists(missing));
   }

   @Test
   void cleanupFailureIsSuppressedOntoPrimaryFailure() throws IOException {
      Path nonEmptyDirectory = Files.createDirectory(temporaryDirectory.resolve("primary.tmp"));
      Files.writeString(nonEmptyDirectory.resolve("child"), "keep");
      IOException primary = new IOException("write failed");

      assertDoesNotThrow(() -> FileUtils.cleanupTemporary(nonEmptyDirectory, primary));

      assertEquals(1, primary.getSuppressed().length);
      assertInstanceOf(java.nio.file.DirectoryNotEmptyException.class, primary.getSuppressed()[0]);
   }

   @Test
   void cleanupFailureWithoutPrimaryRemainsVisible() throws IOException {
      Path nonEmptyDirectory = Files.createDirectory(temporaryDirectory.resolve("locked.tmp"));
      Files.writeString(nonEmptyDirectory.resolve("child"), "keep");

      assertThrows(
         IOException.class,
         () -> FileUtils.cleanupTemporary(nonEmptyDirectory, null)
      );
   }

   @Test
   void failedReplacementPreservesExistingDirectory() throws IOException {
      Path target = Files.createDirectory(temporaryDirectory.resolve("settings.json"));
      Path marker = Files.writeString(target.resolve("keep.txt"), "keep");
      assertThrows(IOException.class, () -> FileUtils.writeUtf8Atomically(target, "replacement"));
      assertEquals("keep", Files.readString(marker));
   }
}
