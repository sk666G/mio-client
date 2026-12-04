package dev.schizo.client.gui.components;

import java.util.Objects;

/** Detached, code-point-aware single-line edit; no configuration writes. */
final class LegacyTextDraft {
   private final String original;
   private String text;
   private int caret;
   private int anchor;

   LegacyTextDraft(String original) {
      this.original = Objects.requireNonNull(original);
      this.text = original;
      this.caret = this.anchor = text.length();
   }

   String text() { return text; }
   int caret() { return caret; }
   int selectionStart() { return Math.min(caret, anchor); }
   int selectionEnd() { return Math.max(caret, anchor); }
   boolean hasSelection() { return caret != anchor; }
   String selectedText() { return text.substring(selectionStart(), selectionEnd()); }
   boolean matchesLive(String live) { return original.equals(live); }
   boolean changed() { return !original.equals(text); }

   void moveTo(int offset, boolean extend) {
      caret = Math.max(0, Math.min(text.length(), offset));
      if (caret > 0 && caret < text.length() && Character.isHighSurrogate(text.charAt(caret - 1))
         && Character.isLowSurrogate(text.charAt(caret))) caret--;
      if (!extend) anchor = caret;
   }

   void selectAll() { anchor = 0; caret = text.length(); }
   void home() { home(false); }
   void end() { end(false); }
   void left() { left(false); }
   void right() { right(false); }
   void home(boolean extend) { moveTo(0, extend); }
   void end(boolean extend) { moveTo(text.length(), extend); }
   void left(boolean extend) {
      if (!extend && hasSelection()) moveTo(selectionStart(), false);
      else if (caret > 0) moveTo(text.offsetByCodePoints(caret, -1), extend);
   }
   void right(boolean extend) {
      if (!extend && hasSelection()) moveTo(selectionEnd(), false);
      else if (caret < text.length()) moveTo(text.offsetByCodePoints(caret, 1), extend);
   }

   // Whitespace-delimited words, matching the native editor's token navigation.
   private static boolean separator(int codePoint) {
      return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
   }

   private int previousWord() {
      int position = caret;
      while (position > 0 && separator(text.codePointBefore(position)))
         position = text.offsetByCodePoints(position, -1);
      while (position > 0 && !separator(text.codePointBefore(position)))
         position = text.offsetByCodePoints(position, -1);
      return position;
   }

   private int nextWord() {
      int position = caret;
      while (position < text.length() && !separator(text.codePointAt(position)))
         position = text.offsetByCodePoints(position, 1);
      while (position < text.length() && separator(text.codePointAt(position)))
         position = text.offsetByCodePoints(position, 1);
      return position;
   }

   void wordLeft(boolean extend) {
      moveTo(!extend && hasSelection() ? selectionStart() : previousWord(), extend);
   }

   void wordRight(boolean extend) {
      moveTo(!extend && hasSelection() ? selectionEnd() : nextWord(), extend);
   }

   void backspaceWord() {
      if (!hasSelection()) anchor = previousWord();
      if (hasSelection()) replaceSelection("");
   }

   void deleteWord() {
      if (!hasSelection()) anchor = nextWord();
      if (hasSelection()) replaceSelection("");
   }

   void backspace() {
      if (hasSelection()) replaceSelection("");
      else if (caret > 0) { anchor = text.offsetByCodePoints(caret, -1); replaceSelection(""); }
   }
   void delete() {
      if (hasSelection()) replaceSelection("");
      else if (caret < text.length()) { anchor = text.offsetByCodePoints(caret, 1); replaceSelection(""); }
   }
   void insert(String input) {
      if (input == null || input.isEmpty()) return;
      replaceSelection(input);
   }

   /** A single-line editor cannot safely present embedded line breaks or control characters.
    * Reject the entire insertion so a selected range is never lost on invalid paste. */
   boolean insertSingleLine(String input) {
      if (input == null || input.isEmpty()) return false;
      if (input.codePoints().anyMatch(cp -> Character.isISOControl(cp) || cp == 0x2028 || cp == 0x2029)) return false;
      this.insert(input);
      return true;
   }

   private void replaceSelection(String input) {
      int start = selectionStart(), end = selectionEnd();
      text = text.substring(0, start) + input + text.substring(end);
      caret = start + input.length();
      // Joining a malformed boundary must never leave the cursor inside a pair.
      if (caret > 0 && caret < text.length() && Character.isHighSurrogate(text.charAt(caret - 1))
         && Character.isLowSurrogate(text.charAt(caret))) caret++;
      anchor = caret;
   }
}
