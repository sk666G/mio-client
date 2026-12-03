/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.managers;

import dev.schizo.client.utils.movement.PlayerMotionPredictor;

import dev.schizo.client.utils.ElapsedTimer;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.ClientLevelRemoveEntityEvent;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.LocalPlayerTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import dev.schizo.client.events.MinecraftRunTickEvent;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MovementPredictionManager implements ClientAccess {
   private final EntityLifetimeCache<Player, PlayerMotionPredictor> playerPredictions = new EntityLifetimeCache<>();
   private final ElapsedTimer predictionTimer = new ElapsedTimer();
   private Vec3 previousPlayerPosition;

   public synchronized Vec3 getAdjustedLocalMotion() {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      if (player == null
         || !this.playerPredictions.owns(ClientAccess.schizoMinecraft.level, player)
         || this.previousPlayerPosition == null) {
         return Vec3.ZERO;
      }
      Vec3 motion = player.position().subtract(this.previousPlayerPosition);
      if (player.isSprinting() && !player.isFallFlying()) {
         motion = motion.multiply((double)0.9F, 1.0D, (double)0.9F);
      }
      return motion;
   }

   public Vec3 getPredictedEyePosition() {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      return player == null
         ? Vec3.ZERO
         : player.getEyePosition().add(this.getAdjustedLocalMotion());
   }

   public MovementPredictionManager() {
      ClientAccess.eventBus.subscribe(this);
   }

   @EventHandler
   private synchronized void onLocalPlayerTickEvent(LocalPlayerTickEvent event) {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      ClientLevel level = ClientAccess.schizoMinecraft.level;
      this.synchronizeOwner(level, player);
      if (player == null || level == null) return;
      this.previousPlayerPosition = new Vec3(player.xo, player.yo, player.zo);
   }

   private void synchronizeOwner(ClientLevel level, LocalPlayer player) {
      if (this.playerPredictions.synchronize(level, player)) {
         this.previousPlayerPosition = null;
         this.predictionTimer.clear();
      }
   }

   @EventHandler
   private synchronized void onMinecraftRunTickEvent(MinecraftRunTickEvent event) {
      ClientLevel level = ClientAccess.schizoMinecraft.level;
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      // Invalidate even on frames with no world or before the refresh throttle expires.
      this.synchronizeOwner(level, player);
      if (level == null || player == null || !this.predictionTimer.hasElapsedAndReset(25L)) {
         return;
      }
      this.playerPredictions.refresh(level.players(), Player::getId,
         PlayerMotionPredictor::new, PlayerMotionPredictor::updatePredictions);
   }

   @EventHandler
   private synchronized void onMinecraftDisconnectEvent(MinecraftDisconnectEvent event) {
      this.playerPredictions.clear();
      this.previousPlayerPosition = null;
      this.predictionTimer.clear();
   }

   public synchronized AABB getPredictedBoundingBox(Player player, int tickIndex) {
      if (!this.playerPredictions.owns(ClientAccess.schizoMinecraft.level, ClientAccess.schizoMinecraft.player)) {
         return player.getBoundingBox();
      }
      PlayerMotionPredictor prediction = this.playerPredictions.get(player.getId(), player);
      if (prediction == null) {
         return player.getBoundingBox();
      }
      List<AABB> positions = prediction.getPredictedBoxes();
      return positions.isEmpty() ? player.getBoundingBox() : positions.get(Math.min(tickIndex, positions.size() - 1));
   }

   @EventHandler
   private synchronized void onClientLevelRemoveEntityEvent(ClientLevelRemoveEntityEvent event) {
      this.playerPredictions.remove(event.getId());
   }

}
