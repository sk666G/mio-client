package dev.schizo.client.gui.components;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DraftClipboardTest {
   @Test void failedCutPreservesEntireSelectionAndSuccessfulCutDeletesIt() {
      var draft = new LegacyTextDraft("a😀b");
      draft.home();
      draft.right();
      draft.right(true);
      assertFalse(DraftClipboard.copySelection(draft, true, text -> { throw new IllegalStateException("clipboard unavailable"); }));
      assertEquals("a😀b", draft.text());
      assertEquals("😀", draft.selectedText());
      var clipboard = new AtomicReference<String>();
      assertTrue(DraftClipboard.copySelection(draft, false, clipboard::set));
      assertEquals("😀", clipboard.get());
      assertEquals("😀", draft.selectedText());
      assertTrue(DraftClipboard.copySelection(draft, true, clipboard::set));
      assertEquals("ab", draft.text());
      assertFalse(draft.hasSelection());
   }

   @Test void emptySelectionDoesNotWriteAndFailedReadDoesNotInvokeInsertion() {
      var draft = new LegacyTextDraft("before");
      assertTrue(DraftClipboard.copySelection(draft, true, text -> fail("no selection")));
      draft.selectAll();
      assertFalse(DraftClipboard.paste(() -> { throw new IllegalStateException("clipboard unavailable"); }, draft::insert));
      assertEquals("before", draft.selectedText());
      assertTrue(DraftClipboard.paste(() -> "", text -> fail("empty clipboard")));
      assertTrue(DraftClipboard.paste(() -> null, text -> fail("null clipboard")));
      assertEquals("before", draft.selectedText());
      assertTrue(DraftClipboard.paste(() -> "after", draft::insert));
      assertEquals("after", draft.text());
   }

   @Test void insertionFailuresAreNotMisreportedAsNativeClipboardFailures() {
      assertThrows(IllegalStateException.class, () -> DraftClipboard.paste(() -> "value", text -> {
         throw new IllegalStateException("insertion failed");
      }));
   }
}
