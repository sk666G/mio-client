package dev.schizo.client.gui.components;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;

class ButtonLabelLinesTest {
   @Test void unchangedLabelsReuseImmutableLinesAndChangesInvalidate() {
      var cache=new ButtonLabelLines<String>(java.util.function.Function.identity());
      var first=cache.resolve("A\nB");
      assertEquals(List.of("A","B"),first);
      assertSame(first,cache.resolve(new String("A\nB")));
      assertEquals(List.of("C"),cache.resolve("C"));
      assertThrows(UnsupportedOperationException.class,()->first.add("D"));
   }
   @Test void retainsDisplayObjectsAcrossEqualLabelsAndRebuildsOnChange() {
      var creations = new java.util.concurrent.atomic.AtomicInteger();
      var cache = new ButtonLabelLines<Object>(line -> {
         creations.incrementAndGet();
         return new Object();
      });
      var first = cache.resolve("A\nB");
      for (int i = 0; i < 1000; i++) {
         var repeated = cache.resolve(new String("A\nB"));
         assertSame(first, repeated);
         assertSame(first.get(0), repeated.get(0));
         assertSame(first.get(1), repeated.get(1));
      }
      assertEquals(2, creations.get());
      assertEquals(1, cache.resolve("C").size());
      assertEquals(3, creations.get());
   }

   @Test void failedMappingLeavesPreviousLabelIntact() {
      var cache = new ButtonLabelLines<String>(line -> {
         if ("bad".equals(line)) throw new IllegalStateException("test");
         return line;
      });
      var previous = cache.resolve("A");
      assertThrows(IllegalStateException.class, () -> cache.resolve("B\nbad"));
      assertSame(previous, cache.resolve("A"));
      assertThrows(IllegalStateException.class, () -> cache.resolve("B\nbad"));
   }

   @Test void preservesLegacyLineSplitting() {
      var cache=new ButtonLabelLines<String>(java.util.function.Function.identity());
      for(String label:List.of("","A","A\n","A\n\nB","\n","\nA"))
         assertEquals(List.of(label.split("\n")),cache.resolve(label));
   }
}
