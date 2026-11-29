/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */
package dev.schizo.client.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;

/** Controls opt-in startup Safe Mode using a marker in the configuration directory. */
public final class SafeModeManager {
   public static final String MARKER_FILE_NAME = ".safe-mode";
   public static final SafeModeManager GLOBAL = new SafeModeManager();

   private Path root;
   private Path marker;
   private volatile boolean active;
   private volatile boolean initialized;
   private volatile boolean armed;
   private volatile boolean unsafeMarker;
   private volatile boolean initializationFailed;

   public synchronized Status initialize(Path configurationRoot) throws IOException {
      Objects.requireNonNull(configurationRoot, "configurationRoot");
      Path normalizedRoot = configurationRoot.toAbsolutePath().normalize();
      if (this.initialized) {
         if (!normalizedRoot.equals(this.root)) {
            throw new IllegalStateException("Safe Mode was already initialized for another configuration directory");
         }
         return this.status();
      }
      if (Files.isSymbolicLink(normalizedRoot)) {
         throw new IOException("Safe Mode configuration root must not be a symbolic link");
      }
      if (!Files.exists(normalizedRoot, LinkOption.NOFOLLOW_LINKS)) {
         Files.createDirectories(normalizedRoot);
      }
      if (Files.isSymbolicLink(normalizedRoot)
         || !Files.isDirectory(normalizedRoot, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Safe Mode configuration root is not a real directory");
      }

      this.root = normalizedRoot;
      this.marker = normalizedRoot.resolve(MARKER_FILE_NAME);
      this.inspectMarker();
      this.active = this.armed;
      this.initialized = true;
      this.initializationFailed = false;
      return this.status();
   }

   /** Fail closed when the configuration root cannot be checked during startup. */
   public synchronized void activateFailSafe() {
      this.active = true;
      this.initializationFailed = true;
      this.initialized = true;
   }

   public boolean isActive() {
      return this.active;
   }

   public synchronized Status status() {
      return new Status(this.active, this.armed, this.unsafeMarker, this.initializationFailed);
   }

   /** Arms Safe Mode for the next process without changing the current session. */
   public synchronized boolean armForNextStartup() throws IOException {
      this.requireInitialized();
      this.requireSafeRoot();
      if (this.inspectMarker() != null) {
         this.requireRegularMarker();
         return false;
      }
      try {
         Files.createFile(this.marker);
      } catch (FileAlreadyExistsException racedCreation) {
         // Another process may have armed Safe Mode. Validate the winning entry.
         if (this.inspectMarker() == null) throw racedCreation;
         this.requireRegularMarker();
         return false;
      }
      this.armed = true;
      this.unsafeMarker = false;
      return true;
   }

   /**
    * Removes the next-startup marker. If this process started in Safe Mode, it remains
    * active until shutdown so modules cannot be enabled mid-session.
    */
   public synchronized boolean disarmForNextStartup() throws IOException {
      this.requireInitialized();
      this.requireSafeRoot();
      BasicFileAttributes attributes = this.inspectMarker();
      if (attributes != null && !attributes.isRegularFile() && !attributes.isSymbolicLink()) {
         throw new IOException("Refusing to remove a Safe Mode marker that is not a regular file or symbolic link");
      }
      boolean removed = attributes != null && Files.deleteIfExists(this.marker);
      this.armed = false;
      this.unsafeMarker = false;
      return removed;
   }

   /** Only confirmed absence is safe to interpret as an unarmed startup. */
   private BasicFileAttributes inspectMarker() throws IOException {
      try {
         BasicFileAttributes attributes = Files.readAttributes(this.marker,
            BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
         this.armed = true;
         this.unsafeMarker = !attributes.isRegularFile();
         return attributes;
      } catch (NoSuchFileException absent) {
         // A missing root is not equivalent to a missing marker.
         this.requireSafeRoot();
         this.armed = false;
         this.unsafeMarker = false;
         return null;
      }
   }

   private void requireRegularMarker() throws IOException {
      if (this.unsafeMarker) throw new IOException("Safe Mode marker is not a regular file");
   }

   private void requireInitialized() {
      if (!this.initialized || this.root == null || this.marker == null) {
         throw new IllegalStateException("Safe Mode has not been initialized");
      }
   }

   private void requireSafeRoot() throws IOException {
      if (Files.isSymbolicLink(this.root)
         || !Files.isDirectory(this.root, LinkOption.NOFOLLOW_LINKS)) {
         throw new IOException("Safe Mode configuration root is no longer a real directory");
      }
   }

   public record Status(boolean active, boolean armed, boolean unsafeMarker, boolean initializationFailed) {
   }
}
