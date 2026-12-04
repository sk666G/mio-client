package dev.schizo.client.modules.player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Bounded, monotonic-time offer history. All access is serialized by its caller. */
final class RecentOfferCache<V> {
   private final int capacity;
   private final long lifetimeNanos;
   private final LinkedHashMap<UUID, Entry<V>> entries = new LinkedHashMap<>();
   private Object world;

   RecentOfferCache(int capacity, long lifetimeNanos) {
      if (capacity < 1 || lifetimeNanos < 1) throw new IllegalArgumentException("Positive cache limits required");
      this.capacity = capacity;
      this.lifetimeNanos = lifetimeNanos;
   }

   void maintain(Object currentWorld, long now) {
      if (world != currentWorld) {
         clear();
         return;
      }
      if (entries.isEmpty()) return;
      var iterator = entries.values().iterator();
      while (iterator.hasNext()) {
         if (now - iterator.next().updatedNanos <= lifetimeNanos) break;
         iterator.remove();
      }
      if (entries.isEmpty()) world = null;
   }

   void put(Object currentWorld, UUID id, List<V> offers, long now) {
      Objects.requireNonNull(currentWorld);
      Objects.requireNonNull(id);
      List<V> snapshot = List.copyOf(offers);
      maintain(currentWorld, now);
      world = currentWorld;
      // Refresh moves the entry to the newest end; expiry order follows update order.
      entries.remove(id);
      entries.put(id, new Entry<>(snapshot, now));
      if (entries.size() > capacity) entries.pollFirstEntry();
   }

   List<V> get(Object currentWorld, UUID id, long now) {
      maintain(currentWorld, now);
      Entry<V> entry = entries.get(id);
      return entry == null ? null : entry.offers;
   }

   void clear() {
      entries.clear();
      world = null;
   }

   int size() {
      return entries.size();
   }

   private record Entry<V>(List<V> offers, long updatedNanos) {}
}
