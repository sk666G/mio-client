/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.render.FontRenderer;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ComponentRenderUtils.class)
public class ComponentRenderUtilsMixin {

   @ModifyExpressionValue(method = "wrapComponents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Font;getSplitter()Lnet/minecraft/client/StringSplitter;"))
   private static StringSplitter useChatFontSplitter(StringSplitter originalSplitter) {
      var fonts = MixinModuleRegistry.clientFonts;
      var renderer = FontRenderer.INSTANCE;
      if (fonts == null || !fonts.isToggled() || !fonts.chatSetting.getValue()
         || !renderer.isCustomRendererAvailable()) {
         return originalSplitter;
      }
      return renderer.getRenderer().getSplitter();
   }

   @ModifyVariable(method = "wrapComponents", at = @At("HEAD"), ordinal = 0, argsOnly = true)
   private static FormattedText highlightOwnName(FormattedText originalText) {
      var chat = MixinModuleRegistry.chatBetterChat;
      return chat == null ? originalText : chat.highlightNames(originalText);
   }

}
