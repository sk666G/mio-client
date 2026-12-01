package dev.schizo.client.render;

import java.util.LinkedHashMap;
import java.util.function.IntToDoubleFunction;

/** Atlas-local, bounded cache of exact legacy string measurements. */
final class AtlasTextWidthCache {
   private static final int MAX_TEXT_LENGTH = 256;
   private final int capacity;
   private final IntToDoubleFunction glyphWidth;
   private final LinkedHashMap<String, Integer> widths = new LinkedHashMap<>(16, 0.75F, true);

   AtlasTextWidthCache(int capacity, IntToDoubleFunction glyphWidth) {
      if (capacity <= 0) throw new IllegalArgumentException("Positive cache capacity required");
      this.capacity = capacity;
      this.glyphWidth = java.util.Objects.requireNonNull(glyphWidth);
   }

   synchronized int width(String text) {
      if (text == null) return 0;
      boolean cacheable = text.length() <= MAX_TEXT_LENGTH;
      if (cacheable) {
         Integer cached = this.widths.get(text);
         if (cached != null) return cached;
      }
      float width = 0F;
      boolean formattingCode = false;
      for (int offset = 0; offset < text.length();) {
         int character = text.codePointAt(offset);
         offset += Character.charCount(character);
         if (formattingCode) formattingCode = false;
         else if (character == '\u00a7') formattingCode = true;
         else width += (float)this.glyphWidth.applyAsDouble(character);
      }
      int result = (int)(width * FontAtlas.LAYOUT_SCALE + 1F);
      if (cacheable) {
         this.widths.put(text, result);
         if (this.widths.size() > this.capacity) this.widths.pollFirstEntry();
      }
      return result;
   }

   synchronized void clear() {
      this.widths.clear();
   }
}
