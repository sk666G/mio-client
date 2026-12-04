package dev.schizo.client.gui.components;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Native clipboard boundary shared by detached, single-line setting editors. */
final class DraftClipboard {
   private DraftClipboard() {}

   static boolean write(String text, Consumer<String> clipboard) {
      try {
         clipboard.accept(text);
         return true;
      } catch (RuntimeException unavailable) {
         return false;
      }
   }

   /** Never delete selected text when the clipboard write throws. */
   static boolean copySelection(LegacyTextDraft draft, boolean cut, Consumer<String> clipboard) {
      if (!draft.hasSelection()) return true;
      if (!write(draft.selectedText(), clipboard)) return false;
      if (cut) draft.delete();
      return true;
   }

   /** A failed native read must not mutate the selection; insertion owns its own validation. */
   static boolean paste(Supplier<String> clipboard, Consumer<String> insert) {
      String text;
      try {
         text = clipboard.get();
      } catch (RuntimeException unavailable) {
         return false;
      }
      if (text != null && !text.isEmpty()) insert.accept(text);
      return true;
   }
}
