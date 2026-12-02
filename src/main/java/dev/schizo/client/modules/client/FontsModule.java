/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.client;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.render.FontSupport;
import dev.schizo.client.utils.chat.ChatUtils;
import net.minecraft.network.chat.Component;
import java.util.concurrent.ThreadLocalRandom;
import dev.schizo.client.events.MinecraftTickEvent;
import dev.schizo.client.events.HudRenderEvent;
import dev.schizo.client.events.ClientInitializationEvent;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.GuiProjectionUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.FontReloadAttempts;
import dev.schizo.client.render.FontLanguage;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.EnumSetting;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.StringSetting;
import dev.schizo.client.settings.options.FontsStyleChoice;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

public class FontsModule extends Module {
   public static FontsModule INSTANCE;

   public final Setting<String> fontSetting;
   public final Setting<FontsStyleChoice> styleSetting;
   public final Setting<Integer> sizeSetting;
   public final Setting<Boolean> antiAliasSetting;
   public final Setting<Boolean> chatSetting;
   private final Setting<Boolean> offsetsSetting;
   public final Setting<Integer> shiftSetting;
   public final Setting<Integer> translateSetting;
   public final Setting<Float> shadowSetting;
   private final Setting<Boolean> extraCharsSetting;
   private final Setting<Boolean> simplifiedChineseSetting;
   private final Setting<Boolean> japaneseSetting;
   private static final AtomicBoolean reloadRequested = new AtomicBoolean(false);
   private static final Runnable RELOAD_RENDERER = () -> reloadRequested.set(true);
   private static int reloadCooldownTicks;
   private final Vector2f transformedPosition;
   private final List<QueuedDraw> queuedDraws;

   public boolean hasReloadCooldown() {
      return reloadCooldownTicks > 0;
   }

   public Set<FontLanguage> getLanguages() {
      FontLanguage cyrillic = FontLanguage.CYRILLIC;
      FontLanguage latin = FontLanguage.LATIN;
      FontLanguage special = FontLanguage.SPECIAL;
      Set<FontLanguage> languages = new HashSet<>(List.of(special, latin, cyrillic));
      Setting<Boolean> japaneseSettingSnapshot = this.japaneseSetting;
      Boolean includeJapanese = japaneseSettingSnapshot.getValue();
      if (includeJapanese) {
         FontLanguage japaneseAlphabet = FontLanguage.JAPANESE_ALPHABET;
         FontLanguage japanese = FontLanguage.JAPANESE;
         languages.addAll(List.of(japanese, japaneseAlphabet));
      }

      Setting<Boolean> chineseSettingSnapshot = this.simplifiedChineseSetting;
      Boolean includeChinese = chineseSettingSnapshot.getValue();
      if (includeChinese) {
         languages.add(FontLanguage.CHINESE);
      }

      return languages;
   }

   @Override
   public void onToggle() {

      reloadCooldownTicks = 3;
      this.validateFont(false);
      if (this.isToggled()) reloadRequested.set(true);
   }

   private void flushQueuedDraws(PoseStack poseStack) {
      if (!this.queuedDraws.isEmpty()) {
         try {
            GuiDrawUtils.flushBatch(() -> {
               for (QueuedDraw draw : this.queuedDraws) draw.render(poseStack);
            });
         } finally {
            this.queuedDraws.clear();
         }
      }
   }

   /** A failed chat render must not replay incomplete queued entries next frame. */
   public void discardQueuedChat() {
      this.queuedDraws.clear();
   }

   public void flushFocusedChat() {
      if (this.queuedDraws.isEmpty()) {
         return;
      }

      try (var projection = GuiProjectionUtils.openGuiProjection()) {
         this.flushQueuedDraws(new PoseStack());
      } finally {
         // Acquisition can fail before the regular batch cleanup is entered.
         this.queuedDraws.clear();
      }
   }

   public void enqueueText(
      Matrix3x2fc transform, FormattedCharSequence text, float x, float y, int color, boolean shadow
   ) {
      this.transformedPosition.set(0.0F);
      transform.transformPosition(x, y, this.transformedPosition);
      this.queuedDraws.add(new FontsModule.QueuedText(text, this.transformedPosition.x(), this.transformedPosition.y(), color, shadow));
   }

   @EventHandler
   private static void onClientInitialized(ClientInitializationEvent event) {
      INSTANCE.setToggled(true);
      reloadRequested.set(true);
   }

   public void enqueueRectangle(
      Matrix3x2fc transform, float left, float top, float right, float bottom, int color
   ) {
      this.transformedPosition.set(0.0F);
      transform.transformPosition(left, top, this.transformedPosition);
      left = this.transformedPosition.x();
      top = this.transformedPosition.y();
      transform.transformPosition(right, bottom, this.transformedPosition);
      this.queuedDraws.add(new FontsModule.QueuedRectangle(left, top, this.transformedPosition.x(), this.transformedPosition.y(), color));
   }

   @EventHandler
   private static void onMinecraftTick(MinecraftTickEvent event) {
      Minecraft minecraft = ClientAccess.schizoMinecraft;
      Window window = minecraft.getWindow();
      long windowHandle = (long)(window.handle());
      if (INSTANCE.isToggled() && GLFW.glfwGetMouseButton(windowHandle, 0) != 1) {
         boolean explicitRequest = reloadRequested.getAndSet(false);
         if (explicitRequest || !FontRenderer.INSTANCE.isCustomRendererAvailable()) {
            FontReloadAttempts.Result result = FontRenderer.INSTANCE.processReload(explicitRequest);
            if (result == FontReloadAttempts.Result.READY) {
               reloadCooldownTicks = 3;
            } else if (result == FontReloadAttempts.Result.DEFERRED && explicitRequest) {
               // Preserve the request; never submit pending geometry from a tick.
               reloadRequested.set(true);
            }
         }
      }

      if (reloadCooldownTicks > 0) {
         reloadCooldownTicks--;
      }
   }

   @EventHandler
   private void onHudRender(HudRenderEvent.Unconditional event) {
      this.flushQueuedDraws(event.getPoseStack());
   }

   public FontsModule() {
      super("Fonts", "Manages the client's font renderer.", ModuleCategory.CLIENT, new String[0]);
      this.fontSetting = this.add(new StringSetting("Font", "Arial"));
      FontsStyleChoice defaultStyle = FontsStyleChoice.PLAIN;
      this.styleSetting = this.add(new EnumSetting<>("Style", defaultStyle));
      this.sizeSetting = this.add(new NumberSetting<>("Size", 17, 12, 20));
      this.antiAliasSetting = this.add(new BooleanSetting("AntiAlias", true));
      this.chatSetting = this.add(new BooleanSetting("Chat", false));
      BooleanSetting offsets = new BooleanSetting("Offsets", false);
      offsets.markAsGroup();
      offsets.markVisibilityDependency();
      this.offsetsSetting = this.add(offsets);
      this.shiftSetting = this.add(new NumberSetting<>("Shift", -1, -4, 4).dependsOn(this.offsetsSetting));
      this.translateSetting = this.add(new NumberSetting<>("Translate", -1, -4, 4).dependsOn(this.offsetsSetting));
      NumberSetting<Float> shadow = new NumberSetting<>("Shadow", 0.7F, 0.5F, 1.0F);
      this.shadowSetting = this.add(shadow.dependsOn(this.offsetsSetting));
      BooleanSetting extraChars = new BooleanSetting("ExtraChars", false);
      extraChars.markAsGroup();
      extraChars.markVisibilityDependency();
      this.extraCharsSetting = this.add(extraChars);
      this.simplifiedChineseSetting = this.add(new BooleanSetting("SimplifiedChinese", false).dependsOn(this.extraCharsSetting));
      this.japaneseSetting = this.add(new BooleanSetting("Japanese", false).dependsOn(this.extraCharsSetting));
      this.transformedPosition = new Vector2f();
      this.queuedDraws = new ArrayList<>();
      this.styleSetting.setChangeCallback(RELOAD_RENDERER);
      // Filtering is selected by ClientRenderTypes at draw time; atlas pixels are unchanged.
      this.japaneseSetting.setChangeCallback(() -> this.validateFont(true));
      this.simplifiedChineseSetting.setChangeCallback(() -> this.validateFont(true));
      this.sizeSetting.setChangeCallback(RELOAD_RENDERER);
      this.fontSetting.setChangeCallback(() -> this.validateFont(true));
      INSTANCE = this;
      ClientAccess.eventBus.subscribeStatic(FontsModule.class);
      this.setDrawn(false);
   }

   public void validateFont(boolean reload) {
      if (UIModule.INSTANCE.languageSetting.getValue() == UIModule.LanguageChoice.CHINESE
         && !this.simplifiedChineseSetting.getValue()) {
         this.simplifiedChineseSetting.setValue(true);
         return;
      }
      boolean chinese = this.simplifiedChineseSetting.getValue();
      boolean japanese = this.japaneseSetting.getValue();
      if (!chinese && !japanese || FontSupport.supports(this.fontSetting.getValue(), chinese, japanese)) {
         if (reload) RELOAD_RENDERER.run();
         return;
      }
      String replacement = null;
      List<String> preferred = chinese
         ? (japanese ? List.of("SansSerif") : List.of("Microsoft YaHei", "Microsoft JhengHei"))
         : List.of("MS PGothic");
      for (String font : preferred) {
         if (FontSupport.supports(font, chinese, japanese)) {
            replacement = font;
            break;
         }
      }
      if (replacement == null) {
         List<String> compatible = FontSupport.getCompatibleFonts(chinese, japanese);
         if (!compatible.isEmpty()) {
            replacement = compatible.get(ThreadLocalRandom.current().nextInt(compatible.size()));
         }
      }
      if (replacement != null) {
         String key = chinese ? (japanese ? "Both" : "Chinese") : "Japanese";
         String characters = chinese ? (japanese ? "Chinese and Japanese" : "Chinese") : "Japanese";
         String fallback = "Your font has been changed to \"%s\" because your old font does not support " + characters + " characters.";
         String message = ClientContext.languageTable.getTranslationOrDefault("fonts." + key + "Unsupported", fallback);
         ChatUtils.printChat(Component.literal(message.formatted(replacement)), ChatUtils.objectSignature(this), ChatUtils.MessagePriority.MID);
         this.fontSetting.setValue(replacement);
      } else if (reload) {
         RELOAD_RENDERER.run();
      }
   }

   private record QueuedText(
      FormattedCharSequence text,
      float x,
      float y,
      int color,
      boolean shadow
   ) implements FontsModule.QueuedDraw {

      @Override
      public void render(PoseStack poseStack) {
         float chatScale = ((Double)ClientAccess.schizoMinecraft.options.chatScale().get()).floatValue();
         if (!Float.isFinite(chatScale) || chatScale <= 0F) return;
         if (chatScale == 1F) {
            FontRenderer.INSTANCE.drawQueuedChat(poseStack, this.text, this.x, this.y, this.color, this.shadow);
            return;
         }
         poseStack.pushPose();

         try {
            poseStack.scale(chatScale, chatScale, 1.0F);
            FontRenderer.INSTANCE.drawQueuedChat(poseStack,this.text,this.x/chatScale,this.y/chatScale,this.color,this.shadow);
         } finally {
            poseStack.popPose();
         }
      }

   }

   interface QueuedDraw {
      void render(PoseStack poseStack);
   }

   private record QueuedRectangle(
      float left,
      float top,
      float right,
      float bottom,
      int color
   ) implements FontsModule.QueuedDraw {
      @Override
      public void render(PoseStack poseStack) {
         GuiDrawUtils.fillRect(
            poseStack,
            this.left,
            this.top,
            this.right,
            this.bottom,
            this.color
         );
      }
   }
}
