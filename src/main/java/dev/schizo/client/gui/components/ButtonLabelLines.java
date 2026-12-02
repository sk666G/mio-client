package dev.schizo.client.gui.components;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** One immutable set of display lines per current label; suppliers remain live. */
final class ButtonLabelLines<T> {
   private final Function<String,T> create;
   private String label;
   private List<T> lines;

   ButtonLabelLines(Function<String,T> create) {
      this.create = Objects.requireNonNull(create);
   }

   List<T> resolve(String next) {
      if (this.lines != null && Objects.equals(this.label, next)) return this.lines;
      Objects.requireNonNull(next);
      List<T> prepared;
      if (next.indexOf('\n') < 0) {
         prepared = List.of(this.create.apply(next));
      } else {
         String[] split = next.split("\\n");
         List<T> mapped = new ArrayList<>(split.length);
         for (String line : split) mapped.add(this.create.apply(line));
         prepared = List.copyOf(mapped);
      }
      // Publish only after every line has been converted successfully.
      this.label = next;
      this.lines = prepared;
      return prepared;
   }
}
