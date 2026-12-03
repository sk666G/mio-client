/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.modules.client.FontsModule;
import dev.schizo.client.modules.player.NameProtectModule;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.ARGB;

public final class FontRenderer implements ClientAccess {
   public static final FontRenderer INSTANCE = new FontRenderer();
   private AtlasTextRenderer renderer;
   private FontAtlasConfiguration appliedConfiguration;
   private final FontReloadAttempts<FontAtlasConfiguration> reloadAttempts = new FontReloadAttempts<>();

   private static NameProtectModule nameProtect() {
      return ClientContext.getModule(NameProtectModule.class);
   }

   private static FontAtlasConfiguration requestedConfiguration() {
      FontsModule fonts = FontsModule.INSTANCE;
      return new FontAtlasConfiguration(fonts.fontSetting.getValue(),
         fonts.sizeSetting.getValue() * 2, fonts.styleSetting.getValue(), fonts.getLanguages());
   }

   public AtlasTextRenderer createRenderer() {
      this.install(requestedConfiguration());
      return this.renderer;
   }

   private void install(FontAtlasConfiguration configuration) {
      if (AtlasTextRenderer.hasPendingGlyphs())
         throw new IllegalStateException("Cannot install a font atlas with pending glyphs");
      AtlasTextRenderer replacement = configuration.prepare();
      try {
         replacement.uploadTexture();
      } catch (RuntimeException | Error failure) {
         // Minecraft publishes the texture before retiring its predecessor.
         // If publication occurred, the corresponding metadata must also become active.
         try {
            if (replacement.isActiveTexture()) {
               this.renderer = replacement;
               this.appliedConfiguration = configuration;
            }
         } catch (RuntimeException | Error inspectionFailure) {
            if (inspectionFailure != failure) failure.addSuppressed(inspectionFailure);
         }
         throw failure;
      }
      this.renderer = replacement;
      this.appliedConfiguration = configuration;
   }

   /** Tick-side installation only. A failed request is retried on a new
    * configuration or an explicit request (including re-enabling Fonts). */
   public FontReloadAttempts.Result processReload(boolean explicitRequest) {
      FontAtlasConfiguration requested = requestedConfiguration();
      return this.reloadAttempts.process(requested, explicitRequest, this.hasActiveRenderer(),
         () -> this.hasActiveRenderer() && requested.equals(this.appliedConfiguration),
         AtlasTextRenderer.hasPendingGlyphs(), () -> this.install(requested),
         failure -> ClientAccess.logger.warn("Unable to install custom font atlas; keeping a usable backend when available", failure));
   }

   public boolean reloadIfNeeded() {
      return this.processReload(true) == FontReloadAttempts.Result.READY;
   }

   private boolean hasActiveRenderer() {
      return this.renderer != null && this.renderer.isActiveTexture();
   }

   /** Pure backend selection: layout and drawing must not trigger GPU installation. */
   public boolean isCustomRendererAvailable() {
      return FontsModule.INSTANCE != null && FontsModule.INSTANCE.isToggled() && this.hasActiveRenderer();
   }

   public int getHeight() {
      return this.isCustomRendererAvailable() ? this.renderer.getHeight() - 1 : 9;
   }

   public void flush() {
      AtlasTextRenderer.flushPending();
   }

   public boolean isFontLoading() {
      return FontsModule.INSTANCE.hasReloadCooldown();
   }

   /** For callers that have already selected the custom backend. */
   public AtlasTextRenderer getRenderer() {
      if (!this.hasActiveRenderer()) {
         throw new IllegalStateException("No active custom font atlas");
      }
      return this.renderer;
   }

   public static int getZOffset() {
      return 0;
   }

   public static int getTranslate() {
      return FontsModule.INSTANCE
         .translateSetting
         .getValue();
   }

   public static int getShift() {
      return FontsModule.INSTANCE.shiftSetting.getValue();
   }

   public static float getShadowOffset() {
      return FontsModule.INSTANCE.shadowSetting.getValue();
   }

   private FontRenderer() {
   }

   /** Width-cache identity, or null when dynamic name substitution can affect metrics. */
   public Object measurementIdentity() {
      var protect=nameProtect();
      if(protect!=null && protect.isToggled() && !this.isWorldUnavailable()) return null;
      return this.isCustomRendererAvailable()
         ? this.renderer.measurementIdentity() : ClientAccess.schizoMinecraft.font;
   }

   public float getWidth(String text) {
      var protect = nameProtect();
      if (protect != null && protect.isToggled() && !this.isWorldUnavailable()) {
         text = protect.protectNames(text);
      }

      return this.isCustomRendererAvailable()
         ? this.renderer.getWidth(text)
         : ClientAccess.schizoMinecraft.font.width(text);
   }

   public static String capitalize(Object value) {
      return FontLabelText.capitalize(value.toString());
   }

   public static String sanitizeFileName(String name) {
      return name.replaceAll("[^a-zA-Z0-9.\\-]", "_");
   }

   public void drawWithoutShadow(
      PoseStack poses, String text, float x, float y, Color color
   ) {
      this.drawWithoutShadow(
         poses, Component.nullToEmpty(text), x, y, color
      );
   }

   public void setRenderer(AtlasTextRenderer renderer) {
      if (renderer != null && renderer != this.renderer) {
         if (!renderer.isActiveTexture() || AtlasTextRenderer.hasPendingGlyphs())
            throw new IllegalStateException("Cannot publish an obsolete atlas or replace pending glyphs");
         this.renderer = renderer;
         this.appliedConfiguration = null;
      }
   }

   public static boolean containsCharacter(String text, int character) {
      return text.indexOf(character) >= 0;
   }

   public float getWidth(FormattedCharSequence sequence) {
      if (sequence == null) return 0;
      var protect = nameProtect();
      // Keep the existing dynamic substitution policy when enabled. Otherwise
      // measure the same visual sequence and backend used by drawing.
      if (protect != null && protect.isToggled() && !this.isWorldUnavailable()) {
         StringBuilder text = new StringBuilder();
         sequence.accept((index, style, codePoint) -> {
            text.appendCodePoint(codePoint);
            return true;
         });
         return this.getWidth(text.toString());
      }
      return this.isCustomRendererAvailable()
         ? FormattedTextWidth.measure(sequence, this.renderer::getCharacterWidth)
         : ClientAccess.schizoMinecraft.font.width(sequence);
   }

   public void drawWithShadow(
      PoseStack poses, Component text, float x, float y, int argb
   ) {
      this.drawWithShadow(poses, text, x, y, argb, DisplayMode.NORMAL);
   }

   public void drawWithShadow(
      PoseStack poses, Component text, float x, float y, int argb, DisplayMode displayMode
   ) {
      if (ARGB.alpha(argb) == 0) {
         return;
      }
      if (this.isCustomRendererAvailable()) {
         this.renderer
            .draw(
               poses, text.getVisualOrderText(), x, y, argb, true
            );
      } else {
         ClientAccess.schizoMinecraft.font
            .drawInBatch(
               text,
               (int)x,
               (int)y,
               argb,
               true,
               poses.last().pose(),
               AtlasTextRenderer.sharedBufferSource(),
               displayMode,
               0,
               15728880
            );
      }
   }

   public void drawWithoutShadow(
      PoseStack poses, Component text, float x, float y, Color color
   ) {
      this.drawWithoutShadow(poses, text, x, y, color.hashCode(), DisplayMode.NORMAL);
   }

   public void drawWithoutShadow(
      PoseStack poses, String text, float x, float y, int argb, DisplayMode displayMode
   ) {
      this.drawWithoutShadow(poses, Component.nullToEmpty(text), x, y, argb, displayMode);
   }

   public void drawWithoutShadow(
      PoseStack poses, Component text, float x, float y, int argb, DisplayMode displayMode
   ) {
      if (ARGB.alpha(argb) == 0) {
         return;
      }
      if (this.isCustomRendererAvailable()) {
         this.renderer
            .draw(
               poses, text.getVisualOrderText(), x, y, argb, false
            );
      } else {
         ClientAccess.schizoMinecraft.font
            .drawInBatch(
               text,
               (int)x,
               (int)y,
               argb,
               false,
               poses.last().pose(),
               AtlasTextRenderer.sharedBufferSource(),
               displayMode,
               0,
               15728880
            );
      }
   }

   /** Queued chat can outlive an atlas invalidation; use the vanilla backend
    * rather than trying to allocate a replacement during geometry submission. */
   public void drawQueuedChat(PoseStack poses, FormattedCharSequence text, float x, float y, int argb, boolean shadow) {
      // Vanilla's legacy alpha normalization must not turn invisible queued text opaque.
      if (text == null || ARGB.alpha(argb) == 0) return;
      if (this.isCustomRendererAvailable()) {
         this.renderer.draw(poses, text, x, y, argb, shadow);
      } else {
         ClientAccess.schizoMinecraft.font.drawInBatch(text, x, y, argb, shadow,
            poses.last().pose(), AtlasTextRenderer.sharedBufferSource(), DisplayMode.NORMAL, 0, 15728880);
      }
   }

   public float getWidth(Component component) {
      return component == null ? 0 : this.getWidth(component.getVisualOrderText());
   }

   public void drawWithShadow(
      PoseStack poses, Component text, float x, float y, float scale, Color color
   ) {
      poses.pushPose();
      try {
         poses.scale(scale, scale, scale);
         this.drawWithShadow(poses, text, x / scale, y / scale, color);
      } finally {
         poses.popPose();
      }
   }

   public void drawWithShadow(
      PoseStack poses, String text, float x, float y, float scale, Color color
   ) {
      this.drawWithShadow(
         poses, Component.nullToEmpty(text), x, y, scale, color
      );
   }

   public void drawWithShadow(
      PoseStack poses, Component text, float x, float y, Color color
   ) {
      this.drawWithShadow(poses, text, x, y, color.hashCode());
   }

   public void drawWithShadow(
      PoseStack poses, Component text, float x, float y, Color color, DisplayMode displayMode
   ) {
      this.drawWithShadow(poses, text, x, y, color.hashCode(), displayMode);
   }

   public void drawWithShadow(
      PoseStack poses, String text, float x, float y, Color color, DisplayMode displayMode
   ) {
      this.drawWithShadow(poses, Component.nullToEmpty(text), x, y, color.hashCode(), displayMode);
   }

   public void drawWithShadow(
      PoseStack poses, String text, float x, float y, Color color
   ) {
      this.drawWithShadow(
         poses, Component.nullToEmpty(text), x, y, color
      );
   }

   public static String capitalizeWords(Object value) {
      return FontLabelText.capitalizeWords(value.toString());
   }
}
