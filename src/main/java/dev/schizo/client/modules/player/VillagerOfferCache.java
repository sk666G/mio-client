/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.player;

import dev.schizo.client.utils.inventory.TradeOfferSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.trading.MerchantOffer;

public final class VillagerOfferCache {
   // Older offers already require reopening after 30 seconds in AutoTrade.
   static final int MAX_CACHED_VILLAGERS = 512;
   static final long FRESHNESS_NANOS = TimeUnit.SECONDS.toNanos(30);
   private final RecentOfferCache<TradeOfferSnapshot> entries =
      new RecentOfferCache<>(MAX_CACHED_VILLAGERS, FRESHNESS_NANOS);

   public synchronized void updateOffers(ClientLevel level, AbstractVillager villager,
                                         Iterable<MerchantOffer> offers) {
      if (level == null || villager == null) return;
      List<TradeOfferSnapshot> snapshots = new ArrayList<>();
      for (MerchantOffer offer : offers) {
         snapshots.add(offer.isOutOfStock()
            ? TradeOfferSnapshot.OUT_OF_STOCK : TradeOfferSnapshot.fromOffer(offer));
      }
      this.entries.put(level, villager.getUUID(), snapshots, System.nanoTime());
   }

   public synchronized List<TradeOfferSnapshot> getOffers(ClientLevel level, UUID villagerId) {
      return this.entries.get(level, villagerId, System.nanoTime());
   }

   public synchronized void maintain(ClientLevel level) {
      this.entries.maintain(level, System.nanoTime());
   }

   public synchronized void clear() {
      this.entries.clear();
   }
}
