package dev.schizo.client.managers;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Client-thread-owned cache; callers serialize access. Entity IDs are not lifetime identities. */
final class EntityLifetimeCache<E, V> {
   private final Map<Integer, Entry<E, V>> entries = new HashMap<>();
   private Object level;
   private Object player;

   boolean owns(Object level, Object player) {
      return level != null && player != null && this.level == level && this.player == player;
   }

   /** Returns true when previous transient state must be discarded. */
   boolean synchronize(Object level, Object player) {
      if (owns(level, player)) return false;
      if (this.level == null && this.player == null && (level == null || player == null)) return false;
      clear();
      if (level != null && player != null) {
         this.level = level;
         this.player = player;
      }
      return true;
   }

   void clear() {
      entries.clear();
      level = null;
      player = null;
   }

   V get(int id, E entity) {
      Entry<E, V> entry = entries.get(id);
      return entry != null && entry.entity == entity ? entry.value : null;
   }

   void remove(int id) {
      entries.remove(id);
   }

   int size() {
      return entries.size();
   }

   /** Replace reused IDs and release entities absent from the current authoritative roster. */
   void refresh(Iterable<? extends E> live, ToIntFunction<? super E> id,
                Function<? super E, ? extends V> create, Consumer<? super V> update) {
      if (level == null || player == null) return;
      for (Entry<E, V> entry : entries.values()) entry.seen = false;
      for (E entity : live) {
         int key = id.applyAsInt(entity);
         Entry<E, V> entry = entries.get(key);
         if (entry == null || entry.entity != entity) {
            entry = new Entry<>(entity, create.apply(entity));
            entries.put(key, entry);
         }
         entry.seen = true;
         update.accept(entry.value);
      }
      entries.values().removeIf(entry -> !entry.seen);
   }

   private static final class Entry<E, V> {
      final E entity;
      final V value;
      boolean seen;

      Entry(E entity, V value) {
         this.entity = entity;
         this.value = value;
      }
   }
}
