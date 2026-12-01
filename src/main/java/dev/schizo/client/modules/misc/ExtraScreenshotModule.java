/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.misc;


import java.util.function.Predicate;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.audio.BuiltinSound;
import dev.schizo.client.utils.ElapsedTimer;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.audio.SoundClip;
import dev.schizo.client.managers.SoundManager;
import dev.schizo.client.utils.chat.ChatUtils;
import dev.schizo.client.utils.collections.NamedIdentifier;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.EnumSetting;
import dev.schizo.client.settings.IdentifierSetting;
import dev.schizo.client.settings.NamedEntry;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent.OpenUrl;
import net.minecraft.network.chat.Component;

public class ExtraScreenshotModule extends Module {
   private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
   private static final String imgurAuthorization = "Client-ID e7c0b6a4c926098";
   private static final long uploadCooldownMillis = 1500L;
   public final Setting<ModeChoice> modeSetting;
   public final Setting<Boolean> deleteFileSetting;
   private final Setting<Boolean> soundSetting;
   private final Setting<NamedIdentifier> pathSetting;
   private final Setting<Float> volumeSetting;
   private final ElapsedTimer uploadTimer;
   private int cooldownMessageIndex;

   private static final HttpClient uploadClient = HttpClient.newHttpClient();

   private void playScreenshotSound() {
      Setting<Boolean> soundOption = this.soundSetting;
      Boolean playSound = soundOption.getValue();
      if (playSound) {
         SoundManager soundManagerSnapshot = ClientContext.soundManager;
         Setting<NamedIdentifier> pathOption = this.pathSetting;
         NamedIdentifier soundId = pathOption.getValue();
         SoundClip soundSnapshot = soundManagerSnapshot.getSound(soundId);
         Setting<Float> volumeOption = this.volumeSetting;
         float soundVolume = volumeOption.getValue();
         soundSnapshot.play(soundVolume);
      }
   }

   private ModeChoice getActiveMode() {
      ModeChoice mode = this.modeSetting.getValue();
      return mode == ModeChoice.COPY && GraphicsEnvironment.isHeadless() ? ModeChoice.NONE : mode;
   }

   public boolean isModeNone() {
      return this.getActiveMode() == ModeChoice.NONE;
   }

   public void processScreenshotBytes(byte[] imageBytes) {
      this.submitScreenshotBytes(imageBytes);
   }

   private CompletableFuture<Boolean> submitScreenshotBytes(byte[] imageBytes) {
      byte[] capturedBytes = imageBytes.clone();
      CompletableFuture<Boolean> result = new CompletableFuture<>();
      Runnable start = () -> {
         try {
            this.beginScreenshotProcessing(capturedBytes, result);
         } catch (RuntimeException failure) {
            LOGGER.warn("Could not begin screenshot processing", failure);
            result.complete(false);
         }
      };
      try {
         if (!ClientAccess.schizoMinecraft.isSameThread()) {
            ClientAccess.schizoMinecraft.executeIfPossible(start);
         } else {
            start.run();
         }
      } catch (RuntimeException dispatchFailure) {
         LOGGER.warn("Could not schedule screenshot processing", dispatchFailure);
         result.complete(false);
      }
      return result;
   }

   private void beginScreenshotProcessing(byte[] imageBytes, CompletableFuture<Boolean> result) {
      ModeChoice mode = this.getActiveMode();
      if (mode == ModeChoice.IMGUR) {
         synchronized (this) {
            if (!this.uploadTimer.hasElapsed(uploadCooldownMillis)) {
               this.cooldownMessageIndex = (this.cooldownMessageIndex + 1) % 3;
               long remaining = uploadCooldownMillis - this.uploadTimer.elapsedMillis();
               var message = Component.literal("Wait " + remaining + "ms before uploading a screenshot").withStyle(ChatFormatting.YELLOW);
               ChatUtils.printChat(message, ChatUtils.createSignature(-34596741 + this.cooldownMessageIndex), ChatUtils.MessagePriority.LOW);
               result.complete(false);
               return;
            }
            this.uploadTimer.reset();
         }
      }

      try {
         this.playScreenshotSound();
      } catch (Exception failure) {
         LOGGER.warn("Could not play screenshot sound", failure);
      }

      if (mode != ModeChoice.IMGUR) {
         this.uploadTimer.reset();
      }
      if (mode == ModeChoice.NONE) {
         result.complete(false);
         return;
      }
      if (mode == ModeChoice.IMGUR) {
         ChatUtils.printChat(Component.literal("Uploading screenshot..."), ChatUtils.moduleSignature(this));
      }

      try {
         ClientAccess.executorService.submit(() -> {
            try {
               result.complete(this.processScreenshotBytesBackground(imageBytes, mode));
            } catch (RuntimeException | Error failure) {
               result.completeExceptionally(failure);
               throw failure;
            }
         });
      } catch (java.util.concurrent.RejectedExecutionException rejected) {
         result.complete(false);
         this.reportProcessingFailure(mode, rejected);
      }
   }

   private boolean processScreenshotBytesBackground(byte[] imageBytes, ModeChoice mode) {
      try {
         if (mode == ModeChoice.COPY) {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (source == null) throw new IOException("Unsupported screenshot format");
            BufferedImage image = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            try {
               graphics.drawImage(source, 0, 0, null);
            } finally {
               graphics.dispose();
            }
            this.copyImageToClipboard(new ClipboardImage(image));
            ClientAccess.schizoMinecraft.executeIfPossible(() ->
               ChatUtils.printChat(Component.literal("Copied screenshot to clipboard."), ChatUtils.moduleSignature(this))
            );
            return true;
         }

         String encoded = URLEncoder.encode(Base64.getEncoder().encodeToString(imageBytes), StandardCharsets.UTF_8);
         HttpRequest request = dev.schizo.client.utils.network.HttpRequests.post("https://api.imgur.com/3/image", BodyPublishers.ofString("image=" + encoded))
            .header("Content-Type", "application/x-www-form-urlencoded").header("Authorization", imgurAuthorization)
            .timeout(Duration.ofSeconds(10)).build();
         HttpResponse<String> response = dev.schizo.client.utils.network.HttpRequests.send(request);
         if (response.statusCode() / 100 != 2) throw new IOException("Imgur returned HTTP " + response.statusCode());
         JsonObject json = ClientAccess.gson.fromJson(response.body(), JsonObject.class);
         if (json == null || !json.has("success") || !json.get("success").getAsBoolean() || !json.has("data")) {
            throw new IOException("Invalid upload response");
         }
         String link = json.getAsJsonObject("data").get("link").getAsString();
         URI uri = URI.create(link);
         if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) {
            throw new IOException("Invalid image link");
         }
         CompletableFuture<Void> delivered = new CompletableFuture<>();
         ClientAccess.schizoMinecraft.executeIfPossible(() -> {
            try {
               ClientAccess.schizoMinecraft.keyboardHandler.setClipboard(link);
               var notification = Component.literal("Copied screenshot link.").withStyle(style -> style.withClickEvent(new OpenUrl(uri)));
               ChatUtils.printChat(notification, -43296436);
               delivered.complete(null);
            } catch (RuntimeException failure) {
               delivered.completeExceptionally(failure);
            }
         });
         delivered.get(3, TimeUnit.SECONDS);
         return true;
      } catch (Exception failure) {
         if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
         this.reportProcessingFailure(mode, failure);
         return false;
      }
   }

   private void reportProcessingFailure(ModeChoice mode, Exception failure) {
      LOGGER.warn("Screenshot {} failed", mode == ModeChoice.COPY ? "copy" : "upload", failure);
      ClientAccess.schizoMinecraft.executeIfPossible(() -> {
         var message = Component.literal(mode == ModeChoice.COPY ? "Failed to copy the screenshot!" : "Failed to upload screenshot to Imgur")
            .withStyle(ChatFormatting.RED);
         ChatUtils.printChat(message, ChatUtils.moduleSignature(this), ChatUtils.MessagePriority.MID);
      });
   }

   @Override
   public String getInfo() {
      Setting<ModeChoice> modeOption = this.modeSetting;
      return FontRenderer.capitalize(modeOption.getValue());
   }

   @Override
   public void onEnable() {
      this.cooldownMessageIndex = 0;
   }

   public boolean shouldDeleteFile() {
      return !this.isModeNone() && this.deleteFileSetting.getValue();
   }

   private void copyImageToClipboard(ClipboardImage image) {
      Toolkit toolkit = Toolkit.getDefaultToolkit();
      Clipboard clipboard = toolkit.getSystemClipboard();
      clipboard.setContents(image, null);
   }

   /** Called on Minecraft's screenshot worker before vanilla owns the image for saving. */
   public boolean processScreenshotBeforeVanilla(NativeImage image, boolean deleteRequested) {
      try {
         byte[] imageBytes = this.encodeScreenshot(image);
         CompletableFuture<Boolean> result = this.submitScreenshotBytes(imageBytes);
         return ScreenshotSaveDecision.suppressVanilla(deleteRequested, result, 15_000L);
      } catch (Exception encodingFailure) {
         LOGGER.warn("Could not prepare extra screenshot processing; preserving vanilla save", encodingFailure);
         return false;
      }
   }

   private byte[] encodeScreenshot(NativeImage image) throws IOException {
      try (ByteArrayOutputStream output = new ByteArrayOutputStream();
           WritableByteChannel channel = Channels.newChannel(output)) {
         if (!image.writeToChannel(channel)) throw new IOException("Screenshot encoding failed");
         return output.toByteArray();
      }
   }

   public ExtraScreenshotModule() {
      super("ExtraScreenshot", "Uploads your screenshots to Imgur/clipboard.", ModuleCategory.MISC, new String[0]);
      this.modeSetting = this.add(new EnumSetting<>("Mode", ModeChoice.COPY));
      Predicate<Object> deleteFile = ignored -> this.modeSetting.getValue() != ModeChoice.NONE;
      this.deleteFileSetting = this.add(new BooleanSetting("DeleteFile", false, deleteFile));
      BooleanSetting sound = new BooleanSetting("Sound", false);
      sound.markVisibilityDependency();
      this.soundSetting = this.add(sound);
      this.pathSetting = this.add(new IdentifierSetting("Path", BuiltinSound.WARNING.getIdentifier()).dependsOn(this.soundSetting));
      this.volumeSetting = this.add(new NumberSetting<>("Volume", 1.0F, 0.0F, 1.0F).dependsOn(this.soundSetting));
      this.uploadTimer = new ElapsedTimer();
      this.cooldownMessageIndex = 0;
   }

   public enum ModeChoice implements NamedEntry {
      NONE("None"),
      COPY("Copy"),
      IMGUR("Imgur");

      private final String displayName;

      @Override
      public String getName() {
         return this.displayName;
      }

      ModeChoice(String displayName) {
         this.displayName = displayName;
      }
   }
}
