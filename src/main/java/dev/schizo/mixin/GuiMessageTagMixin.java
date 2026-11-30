/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import dev.schizo.client.ClientContext;
import dev.schizo.client.modules.client.NotificationsModule;
import dev.schizo.client.utils.chat.ChatUtils;
import net.minecraft.client.GuiMessageTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GuiMessageTag.class)
public class GuiMessageTagMixin {

   @Inject(method = "indicatorColor", at = @At("HEAD"), cancellable = true)
   private void overrideClientMessageIndicatorColor(CallbackInfoReturnable<Integer> callback) {
      if ((Object)this == ChatUtils.MESSAGE_TAG) {
         NotificationsModule notifications = ClientContext.getModule(NotificationsModule.class);
         callback.setReturnValue(notifications == null ? 0xFFFF0000 : notifications.getBracketColor());
         callback.cancel();
      }
   }
}
