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
