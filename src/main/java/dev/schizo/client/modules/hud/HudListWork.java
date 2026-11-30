package dev.schizo.client.modules.hud;

import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/** Avoid repeated HUD list work without suppressing live label updates or stable ties. */
final class HudListWork {
   private HudListWork() {}

   static <T> boolean sortIfNeeded(List<T> rows, Comparator<? super T> order) {
      Iterator<T> iterator = rows.iterator();
      if (!iterator.hasNext()) return false;
      T previous = iterator.next();
      while (iterator.hasNext()) {
         T next = iterator.next();
         if (order.compare(previous, next) > 0) {
            rows.sort(order);
            return true;
         }
         previous = next;
      }
      return false;
   }

   /** Evaluate the live label each time, creating its display object only when it changes. */
   static <T> Supplier<T> reuseLabel(Supplier<String> source, Function<String, T> create) {
      return new Supplier<>() {
         private String lastLabel;
         private T cached;
         private boolean initialized;

         @Override public T get() {
            String label = source.get();
            if (!initialized || !Objects.equals(lastLabel, label)) {
               cached = create.apply(label);
               lastLabel = label;
               initialized = true;
            }
            return cached;
         }
      };
   }
}
