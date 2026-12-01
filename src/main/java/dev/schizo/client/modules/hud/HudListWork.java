package dev.schizo.client.modules.hud;

import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.BiFunction;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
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

   /** Read the live integer on every sample; format and allocate only when its value changes. */
   static <T> Supplier<T> reuseIntLabel(IntSupplier source, IntFunction<T> create) {
      return new Supplier<>() {
         private int lastValue;
         private T cached;
         private boolean initialized;

         @Override public T get() {
            int value = source.getAsInt();
            if (!initialized || lastValue != value) {
               cached = create.apply(value);
               lastValue = value;
               initialized = true;
            }
            return cached;
         }
      };
   }

   /** A single cached label keyed by both integer inputs, with explicit session invalidation. */
   static final class IntPairCache<T> {
      private int first, second;
      private T cached;
      private boolean initialized;

      T get(int first, int second, BiFunction<Integer, Integer, T> create) {
         if (!initialized || this.first != first || this.second != second) {
            cached = create.apply(first, second);
            this.first = first;
            this.second = second;
            initialized = true;
         }
         return cached;
      }

      T last() { return cached; }

      void clear() {
         cached = null;
         initialized = false;
      }
   }

   /** Preserve formatter semantics, including signed zero and changes to the formatting locale. */
   static <T> Supplier<T> reuseDecimalLabel(DoubleSupplier source, DoubleFunction<T> create) {
      return new Supplier<>() {
         private long lastBits;
         private Locale lastLocale;
         private T cached;

         @Override public T get() {
            double value = source.getAsDouble();
            long bits = Double.doubleToLongBits(value);
            Locale locale = Locale.getDefault(Locale.Category.FORMAT);
            if (lastLocale == null || lastBits != bits || !locale.equals(lastLocale)) {
               cached = create.apply(value);
               lastBits = bits;
               lastLocale = locale;
            }
            return cached;
         }
      };
   }

   /** Evaluate the live label each time, creating its display object only when it changes. */
   static <T> Supplier<T> reuseLabel(Supplier<String> source, Function<String, T> create) {
      LabelCache<T> cache = new LabelCache<>(create);
      return () -> cache.get(source.get());
   }

   /** Retain one display object for a label, including across equal-string refreshes. */
   static final class LabelCache<T> {
      private final Function<String, T> create;
      private String lastLabel;
      private T cached;
      private boolean initialized;

      LabelCache(Function<String, T> create) {
         this.create = Objects.requireNonNull(create);
      }

      T get(String label) {
         if (!this.initialized || !Objects.equals(this.lastLabel, label)) {
            T next = this.create.apply(label);
            this.cached = next;
            this.lastLabel = label;
            this.initialized = true;
         }
         return this.cached;
      }
   }
}
