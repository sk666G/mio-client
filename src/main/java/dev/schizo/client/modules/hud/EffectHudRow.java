/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.ClientAccess;

import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

public class EffectHudRow extends HudTextRow implements ClientAccess {
   private final Holder<MobEffect> effectHolder;

   public EffectHudRow(Holder<MobEffect> holder, Supplier<?> visibilitySupplier) {
      super(
         HudListWork.reuseLabel(() -> {
            LocalPlayer player = ClientAccess.schizoMinecraft.player;
            ClientLevel level = ClientAccess.schizoMinecraft.level;
            if (player == null || level == null) {
               return "";
            }
            MobEffectInstance effectInstance = (MobEffectInstance)player.getActiveEffectsMap().get(holder);
            if (effectInstance == null) {
               return "";
            }
            float durationScale = 1.0F;
            TickRateManager tickRateManager = level.tickRateManager();
            float tickRate = tickRateManager.tickrate();
            Component durationComponent = MobEffectUtil.formatDuration(effectInstance, durationScale, tickRate);
            return formatLabel(holder.value().getDisplayName().getString(),
               effectInstance.getAmplifier(), durationComponent.getString());
         }, text -> text.isEmpty() ? Component.empty() : Component.literal(text)),
         visibilitySupplier
      );
      this.effectHolder = holder;
   }

   static String formatLabel(String name, int amplifier, String duration) {
      String time = duration.startsWith("0") ? duration.substring(1) : duration;
      String level = amplifier == 0 ? "" : (amplifier + 1) + " ";
      return name + " " + level + ChatFormatting.WHITE + time;
   }

   public Holder<MobEffect> getEffectHolder() {
      return this.effectHolder;
   }

}
