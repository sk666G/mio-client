package dev.schizo.client.render;

import java.util.Locale;

/** Pure display-label formatting; does not initialize the renderer. */
final class FontLabelText {
   private FontLabelText() {}

   static String capitalize(String text) {
      if (text.isEmpty()) return text;
      int first = text.codePointAt(0);
      return new StringBuilder(text.length())
         .appendCodePoint(Character.toUpperCase(first))
         .append(text.substring(Character.charCount(first)).toLowerCase(Locale.ROOT))
         .toString();
   }

   static String capitalizeWords(String text) {
      StringBuilder result = new StringBuilder(text.length());
      int start = 0;
      while (start < text.length()) {
         while (start < text.length() && text.charAt(start) == ' ') start++;
         if (start == text.length()) break;
         int end = text.indexOf(' ', start);
         if (end < 0) end = text.length();
         if (result.length() != 0) result.append(' ');
         result.append(capitalize(text.substring(start, end)));
         start = end;
      }
      return result.toString();
   }
}
