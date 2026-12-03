package dev.schizo.client.utils;

import java.lang.ref.WeakReference;

/** Distance within one player/level identity. Large discontinuities are reported as teleports. */
public final class TravelSession {
   private WeakReference<Object> player;
   private WeakReference<Object> level;
   private double x, y, z;
   private double distance;
   private long started;
   private int discontinuities;

   public void sample(Object player, Object level, double x, double y, double z, long now) {
      if (player == null || level == null || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
         this.clear();
         return;
      }
      if (!this.owns(player, level)) {
         this.clear();
         this.player = new WeakReference<>(player);
         this.level = new WeakReference<>(level);
         this.started = now;
      } else {
         double dx = x - this.x, dy = y - this.y, dz = z - this.z;
         double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
         if (step <= 64.0) this.distance += step;
         else this.discontinuities++;
      }
      this.x = x;
      this.y = y;
      this.z = z;
   }

   private boolean owns(Object player, Object level) {
      return player != null && level != null && this.player != null && this.level != null
         && this.player.get() == player && this.level.get() == level;
   }

   /** Release the previous session without sampling movement during frame-only ticks. */
   public void invalidateUnlessOwnedBy(Object player, Object level) {
      if (!this.owns(player, level)) this.clear();
   }

   public Snapshot snapshot(long now) {
      if (this.player == null || this.level == null
         || this.player.get() == null || this.level.get() == null) {
         this.clear();
         return new Snapshot(0, 0, 0);
      }
      long duration = Math.max(0, now - this.started);
      return new Snapshot(this.distance, duration / 1_000_000_000.0, this.discontinuities);
   }

   public void clear() {
      this.player = null;
      this.level = null;
      this.x = this.y = this.z = 0;
      this.started = 0;
      this.distance = 0;
      this.discontinuities = 0;
   }

   public record Snapshot(double distance, double seconds, int discontinuities) {}
}
