package dev.schizo.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Client-side waypoint work; no world reads or retained sort scratch space. */
final class WaypointRenderWorkload {
   private WaypointRenderWorkload() {}

   /** Stable ascending order, with at most one expensive key evaluation per entry. */
   static <T> void sortByKey(List<T> values, ToDoubleFunction<? super T> key) {
      if (values.size() < 2) return;
      List<Keyed<T>> keyed = new ArrayList<>(values.size());
      for (T value : values) {
         keyed.add(new Keyed<>(value, key.applyAsDouble(value)));
      }
      keyed.sort(Comparator.comparingDouble(Keyed<T>::key));
      for (int i = 0; i < keyed.size(); i++) {
         values.set(i, keyed.get(i).value());
      }
   }

   private record Keyed<T>(T value, double key) {}

   /** Publish the owner and contents together; a replaced client level cannot consume old data. */
   record Snapshot<T>(Object world, List<T> entries) {
      Snapshot {
         entries = List.copyOf(entries);
      }

      static <T> Snapshot<T> empty() {
         return new Snapshot<>(null, List.of());
      }

      boolean belongsTo(Object currentWorld) {
         return currentWorld != null && currentWorld == world;
      }

      List<T> entriesFor(Object currentWorld) {
         return belongsTo(currentWorld) ? entries : List.of();
      }
   }
}
