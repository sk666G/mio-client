/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.events.ConnectScreenConnectEvent;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.modules.misc.AutoReconnectModule;
import dev.schizo.client.utils.ReconnectTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public class ConnectScreenMixin {
   @Shadow @Final Screen parent;
   @Shadow volatile boolean aborted;

   @Inject(method = "connect", at = @At("HEAD"), cancellable = true)
   private void recordServerConnection(
      Minecraft minecraft, ServerAddress address, ServerData serverData, TransferState transferState, CallbackInfo callback
   ) {
      ServerData resolvedServerData = serverData;
      if (resolvedServerData == null) {
         resolvedServerData = new ServerData("Schizo", ReconnectTarget.formatAddress(address.getHost(), address.getPort()), Type.OTHER);
      }

      ConnectScreenConnectEvent event = new ConnectScreenConnectEvent(resolvedServerData.ip);
      ClientAccess.eventBus.postCancellable(event);
      if (event.isCancelled()) {
         callback.cancel();
         this.aborted = true;
         // The connecting screen may already be displayed; no connector is started on this path.
         if (minecraft.screen == (Object)this) {
            minecraft.setScreen(this.parent);
         }
         return;
      }
      if (ClientContext.serverStateManager != null) {
         ClientContext.serverStateManager.setServerData(resolvedServerData);
      }
      AutoReconnectModule module = MixinModuleRegistry.disconnectAutoReconnect;
      if (module != null) {
         module.attempts.beginConnection(resolvedServerData.ip);
      }
   }
}
