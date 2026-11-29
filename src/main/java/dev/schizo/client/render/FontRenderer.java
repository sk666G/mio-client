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

   /**
    * Consume a reload only when no old-atlas glyph batch is pending.
    * False means the request must be retained for a later tick.
    */
   public boolean reloadIfNeeded() {
      FontAtlasConfiguration requested = requestedConfiguration();
      if (this.renderer != null && requested.equals(this.appliedConfiguration) && this.renderer.isActiveTexture()) return true;
      if (AtlasTextRenderer.hasPendingGlyphs()) return false;
      this.install(requested);
      return true;
   }

   public int getHeight() {
      if (FontsModule.INSTANCE.isToggled()
         && this.renderer != null) {
         return this.getRenderer().getHeight() - 1;
      } else {
         if (ClientAccess.schizoMinecraft.font == null) {
            return 9;
         }
         java.util.Objects.requireNonNull(ClientAccess.schizoMinecraft.font);
         return 9;
      }
   }

   public void flush() {
      // Keep the custom-font initialization path when enabled, but vanilla
      // buffering does not require constructing or uploading an atlas.
      if (this.renderer == null && FontsModule.INSTANCE.isToggled()) {
         this.getRenderer();
      }
      AtlasTextRenderer.flushPending();
   }

   public boolean isFontLoading() {
      return FontsModule.INSTANCE.hasReloadCooldown();
   }

   public AtlasTextRenderer getRenderer() {
      if (this.renderer == null || !this.renderer.isActiveTexture()) {
         this.install(requestedConfiguration());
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
      return FontsModule.INSTANCE.isToggled() && renderer!=null ? renderer : ClientAccess.schizoMinecraft.font;
   }

   public float getWidth(String text) {
      if (nameProtect().isToggled()
         && !this.isWorldUnavailable()) {
         text = nameProtect().protectNames(text);
      }

      return FontsModule.INSTANCE.isToggled()
            && this.renderer != null
         ? this.getRenderer().getWidth(text)
         : ClientAccess.schizoMinecraft.font.width(text);
   }

   public static String capitalize(Object value) {
      return Character.toUpperCase(value.toString().charAt(0)) + value.toString().toLowerCase().substring(1);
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
      for (int index = 0; index < text.length(); index++) {
         if (text.charAt(index) == character) {
            return true;
         }
      }
      return false;
   }

   public float getWidth(FormattedCharSequence sequence) {
      StringBuilder text = new StringBuilder();
      sequence.accept((index, style, codePoint) -> {
         text.appendCodePoint(codePoint);
         return true;
      });
      return this.getWidth(text.toString());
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
      if (FontsModule.INSTANCE.isToggled()) {
         this.getRenderer()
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
      if (FontsModule.INSTANCE.isToggled()) {
         this.getRenderer()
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

   public float getWidth(Component component) {
      return this.getWidth(component.getString());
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
      StringBuilder result = new StringBuilder();
      String text = value.toString();

      for (String word : text.split(" ")) {
         result.append(capitalize(word));
         result.append(" ");
      }

      result.deleteCharAt(Math.max(result.length() - 1, 0));
      return result.toString();
   }
}
