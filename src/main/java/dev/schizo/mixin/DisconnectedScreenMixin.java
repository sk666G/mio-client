/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import dev.schizo.client.modules.misc.AutoReconnectModule;
import dev.schizo.client.utils.MonotonicCountdown;
import dev.schizo.client.utils.ReconnectTarget;
import dev.schizo.client.ClientContext;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.modules.client.UIModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.Builder;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisconnectedScreen.class)
public class DisconnectedScreenMixin extends Screen {
   @Unique
   private long reconnectTimerStartNanos;
   @Unique
   private boolean reconnectTimerStarted;
   @Unique
   private ReconnectTarget<ServerData> reconnectTarget;
   @Shadow
   @Final
   private DisconnectionDetails details;
   @Shadow
   @Final
   private LinearLayout layout;
   @Unique
   private Button reconnectButton;
   @Unique
   private Button autoReconnectButton;

   protected DisconnectedScreenMixin(Component title) {
      super(title);
   }

   @Inject(method = "init()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/DisconnectedScreen;repositionElements()V", shift = Shift.BEFORE))
   private void addReconnectButtons(CallbackInfo callback) {
      if (!this.reconnectTimerStarted) {
         this.reconnectTimerStartNanos = System.nanoTime();
         this.reconnectTimerStarted = true;
      }

      AutoReconnectModule autoReconnectModule = MixinModuleRegistry.disconnectAutoReconnect;
      if (autoReconnectModule == null || ClientContext.serverStateManager == null) {
         return;
      }

      if (this.reconnectTarget == null) {
         ServerData serverData = ClientContext.serverStateManager.getServerData();
         this.reconnectTarget = new ReconnectTarget<>(serverData, serverData == null ? null : serverData.ip);
         if (serverData != null) {
            autoReconnectModule.attempts.select(this.reconnectTarget.address());
         }
      }

      Builder reconnectBuilder = Button.builder(
            Component.literal("Reconnect"),
            button -> this.startReconnect(autoReconnectModule, false)
         )
         .width(200);
      Builder autoReconnectBuilder = Button.builder(
            Component.literal("AutoReconnect"),
            button -> {
               if (!this.canReconnect()) {
                  return;
               }
               if (!autoReconnectModule.isToggled()) {
                  ClientContext.serverStateManager.autoLogged = false;
               }

               autoReconnectModule.toggle();
               autoReconnectModule.attempts.select(this.reconnectTarget.address());
               this.reconnectTimerStartNanos = System.nanoTime();
            }
         )
         .width(200);
      this.reconnectButton = reconnectBuilder.build();
      this.autoReconnectButton = autoReconnectBuilder.build();
      if (this.reconnectTarget.data() != null) {
         this.addRenderableWidget(this.reconnectButton);
         this.addRenderableWidget(this.autoReconnectButton);
      }
   }

   @Inject(method = "repositionElements", at = @At("TAIL"))
   private void repositionReconnectButtons(CallbackInfo callback) {
      if (this.reconnectButton != null) {
         int buttonX = this.width
               / (
                  2
               )
            - 100;
         this.reconnectButton
            .setPosition(
               buttonX,
               Math.min(
                     this.height
                           / 2
                        + this.layout.getHeight()
                           / 2,
                     this.height
                        - 30
                  )
                  - 1
            );
         this.autoReconnectButton
            .setPosition(
               buttonX,
               Math.min(
                     this.height
                           / 2
                        + this.layout.getHeight()
                           / 2,
                     this.height
                        - 30
                  )
                  + 20
            );
      }
   }

   @Override
   public boolean keyPressed(KeyEvent keyEvent) {
      UIModule uiModule = MixinModuleRegistry.minecraftUiModule;
      if (uiModule != null
         && keyEvent.key() == uiModule.getKeybind().code()
         && !(this.getFocused() instanceof EditBox)) {
         uiModule.enable();
         ClientContext.getClickGui().open();
         return false;
      }
      return super.keyPressed(keyEvent);
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      AutoReconnectModule autoReconnectModule = MixinModuleRegistry.disconnectAutoReconnect;
      if (this.autoReconnectButton == null || autoReconnectModule == null
            || ClientContext.serverStateManager == null) {
         super.render(graphics, mouseX, mouseY, partialTick);
         return;
      }

      this.tryAutoReconnect();
      if (this.minecraft.screen != this) {
         return;
      }
      this.autoReconnectButton.setMessage(this.getAutoReconnectButtonMessage());
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   @Unique
   private boolean canReconnect() {
      if (this.reconnectTarget == null || this.minecraft == null || ClientContext.serverStateManager == null) {
         return false;
      }
      ServerData current = ClientContext.serverStateManager.getServerData();
      return this.reconnectTarget.canStart(
         this.minecraft.screen == this, current, current == null ? null : current.ip
      );
   }

   @Unique
   private void startReconnect(AutoReconnectModule module, boolean automatic) {
      if (!this.canReconnect()) {
         return;
      }
      ServerData current = ClientContext.serverStateManager.getServerData();
      if (!this.reconnectTarget.tryStart(
         this.minecraft.screen == this, current, current == null ? null : current.ip,
         () -> {
            if (!automatic) {
               return true;
            }
            if (!module.isToggled() || ClientContext.serverStateManager.autoLogged) {
               return false;
            }
            module.attempts.select(this.reconnectTarget.address());
            return module.attempts.claim(module.attemptsSetting.getValue());
         }
      )) {
         return;
      }
      ConnectScreen.startConnecting(
         new JoinMultiplayerScreen(new TitleScreen()),
         this.minecraft,
         ServerAddress.parseString(this.reconnectTarget.address()),
         this.reconnectTarget.data(),
         true,
         null
      );
   }

   private void tryAutoReconnect() {
      AutoReconnectModule module = MixinModuleRegistry.disconnectAutoReconnect;
      if (module == null || !module.isToggled() || !this.canReconnect()
         || ClientContext.serverStateManager.autoLogged) {
         return;
      }

      if (this.getReconnectSecondsRemaining(module) <= 0.0F) {
         this.startReconnect(module, true);
      }
   }

   private Component getAutoReconnectButtonMessage() {
      MutableComponent message = Component.literal("AutoReconnect ");
      AutoReconnectModule module = MixinModuleRegistry.disconnectAutoReconnect;
      if (module == null || ClientContext.serverStateManager == null) {
         return message.append(ChatFormatting.RED + "OFF");
      }
      if (module.attempts.exhausted(module.attemptsSetting.getValue())) {
         return message.append(ChatFormatting.RED + "Retry limit");
      }
      if (ClientContext.serverStateManager.autoLogged) {
         return message.append(ChatFormatting.RED + "AutoLogged");
      }

      float remainingSeconds = this.getReconnectSecondsRemaining(module);
      return module.isToggled()
         ? message.append(ChatFormatting.GREEN + "%.1fs".formatted(remainingSeconds))
         : message.append(ChatFormatting.RED + "OFF");
   }

   private float getReconnectSecondsRemaining(AutoReconnectModule module) {
      if (module == null) {
         return 0.1F;
      }

      float delaySeconds = module.secondsSetting.getValue()
         + module.minutesSetting.getValue() * 60;
      double delay = module.attempts.delaySeconds(delaySeconds, module.backoffSetting.getValue());
      return MonotonicCountdown.remainingSeconds(
         this.reconnectTimerStartNanos,
         System.nanoTime(),
         (float)delay
      );
   }
}
