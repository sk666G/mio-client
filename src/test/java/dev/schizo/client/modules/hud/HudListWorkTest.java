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
