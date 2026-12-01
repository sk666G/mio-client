package dev.schizo.client.modules.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudListWorkTest {
   private record Row(String name, int width) {}

   @Test void avoidsSortingAlreadyOrderedRowsAndPreservesEqualWidthOrder() {
      var a = new Row("z", 10);
      var b = new Row("a", 10);
      var c = new Row("m", 5);
      var rows = new ArrayList<>(List.of(a, b, c));
      Comparator<Row> widthOrder = Comparator.comparingInt(Row::width).reversed();
      assertFalse(HudListWork.sortIfNeeded(rows, widthOrder));
      assertEquals(List.of(a, b, c), rows);
      assertTrue(HudListWork.sortIfNeeded(rows, Comparator.comparing(Row::name)));
      assertEquals(List.of(b, c, a), rows);
      assertTrue(HudListWork.sortIfNeeded(rows, widthOrder));
      assertEquals(List.of(b, a, c), rows);
      assertFalse(HudListWork.sortIfNeeded(rows, widthOrder));
      assertFalse(HudListWork.sortIfNeeded(new ArrayList<Row>(), widthOrder));
   }

   @Test void integerLabelsReadEverySampleAndAllocateOnlyForChangedValues() {
      var value = new AtomicInteger(0);
      var reads = new AtomicInteger();
      var creates = new AtomicInteger();
      var supplier = HudListWork.reuseIntLabel(() -> {
         reads.incrementAndGet();
         return value.get();
      }, number -> {
         creates.incrementAndGet();
         return new StringBuilder("FPS ").append(number);
      });
      var initial = supplier.get();
      assertEquals("FPS 0", initial.toString());
      for (int i = 0; i < 120; i++) assertSame(initial, supplier.get());
      assertEquals(121, reads.get());
      assertEquals(1, creates.get());
      value.set(60);
      var changed = supplier.get();
      assertNotSame(initial, changed);
      assertEquals("FPS 60", changed.toString());
      assertSame(changed, supplier.get());
      value.set(Integer.MIN_VALUE);
      assertEquals("FPS -2147483648", supplier.get().toString());
      value.set(0);
      assertEquals("FPS 0", supplier.get().toString());
      assertEquals(125, reads.get());
      assertEquals(4, creates.get());
   }

   @Test void decimalLabelsRetainExactValueAndLocaleSemantics() {
      var old = java.util.Locale.getDefault(java.util.Locale.Category.FORMAT);
      var value = new AtomicReference<>(0.0);
      var reads = new AtomicInteger();
      var creates = new AtomicInteger();
      try {
         java.util.Locale.setDefault(java.util.Locale.Category.FORMAT, java.util.Locale.US);
         var supplier = HudListWork.reuseDecimalLabel(() -> {
            reads.incrementAndGet();
            return value.get();
         }, number -> {
            creates.incrementAndGet();
            return new StringBuilder("%.2f".formatted((float)number));
         });
         var first = supplier.get();
         assertEquals("0.00", first.toString());
         for (int i = 0; i < 120; i++) assertSame(first, supplier.get());
         assertEquals(121, reads.get());
         assertEquals(1, creates.get());
         value.set(-0.0);
         assertEquals("-0.00", supplier.get().toString());
         value.set(1.235);
         assertEquals("%.2f".formatted((float)1.235), supplier.get().toString());
         java.util.Locale.setDefault(java.util.Locale.Category.FORMAT, java.util.Locale.GERMANY);
         assertEquals("%.2f".formatted((float)1.235), supplier.get().toString());
         assertEquals(4, creates.get());
         value.set(Double.NaN);
         var nan = supplier.get();
         assertEquals("NaN", nan.toString());
         assertSame(nan, supplier.get());
         value.set(Double.POSITIVE_INFINITY);
         assertEquals("Infinity", supplier.get().toString());
         assertEquals(6, creates.get());
      } finally {
         java.util.Locale.setDefault(java.util.Locale.Category.FORMAT, old);
      }
   }

   @Test void pairedIntegerCacheInvalidatesOnEitherInputOrSessionReset() {
      var cache = new HudListWork.IntPairCache<StringBuilder>();
      var calls = new AtomicInteger();
      java.util.function.BiFunction<Integer, Integer, StringBuilder> create = (max, damage) -> {
         calls.incrementAndGet();
         return new StringBuilder().append(max - damage).append('/').append(max);
      };
      assertNull(cache.last());
      var first = cache.get(100, 25, create);
      assertEquals("75/100", first.toString());
      assertSame(first, cache.last());
      assertSame(first, cache.get(100, 25, create));
      var differentMax = cache.get(200, 125, create);
      assertEquals("75/200", differentMax.toString());
      assertNotSame(first, differentMax);
      assertEquals("74/200", cache.get(200, 126, create).toString());
      assertEquals(3, calls.get());
      cache.clear();
      assertNull(cache.last());
      assertEquals("74/200", cache.get(200, 126, create).toString());
      assertEquals(4, calls.get());
   }

   @Test void readsLiveLabelButReusesDisplayObjectUntilTextChanges() {
      var label = new AtomicReference<>("FPS 60");
      var reads = new AtomicInteger();
      var creates = new AtomicInteger();
      var supplier = HudListWork.reuseLabel(() -> {
         reads.incrementAndGet();
         return label.get();
      }, value -> {
         creates.incrementAndGet();
         return new StringBuilder(value);
      });
      var first = supplier.get();
      label.set(new String("FPS 60"));
      assertSame(first, supplier.get());
      assertEquals(2, reads.get());
      assertEquals(1, creates.get());
      label.set("FPS 61");
      var second = supplier.get();
      assertNotSame(first, second);
      assertEquals("FPS 61", second.toString());
      assertSame(second, supplier.get());
      assertEquals(4, reads.get());
      assertEquals(2, creates.get());
   }
}
