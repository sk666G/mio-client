package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudLayoutPreviewTest {
   private record Layout(String anchor, float size, float derivedX) {}

   @Test
   void renderDerivedGeometryDoesNotRevokePreviewOwnershipOrCreateNoOpHistory() {
      var before = new Layout("right", 1, 100);
      var previewed = new Layout("right", 2, 100);
      java.util.function.BiPredicate<Layout, Layout> editableFields = (a, b) -> a.anchor().equals(b.anchor()) && a.size() == b.size();
      var history = new HudLayoutHistory<Layout>(100);
      assertEquals(before, new HudLayoutPreview<>(before, previewed, history, editableFields).cancel(new Layout("right", 2, 80)));
      assertNull(new HudLayoutPreview<>(before, previewed, history, editableFields).cancel(new Layout("left", 2, 80)));
      assertTrue(new HudLayoutPreview<>(before, before, history, editableFields).commit(new Layout("right", 1, 90)));
      assertFalse(history.canUndo());
   }

   @Test
   void pendingGestureRejectsPreviewCommitWithoutTouchingHistory() {
      var history = new HudLayoutHistory<String>(100);
      history.record("older");
      history.undo("original", ignored -> {});
      var preview = new HudLayoutPreview<>("original", "preview", history);
      history.beginEdit("preview");
      assertFalse(preview.commit("preview"));
      assertTrue(history.hasPendingEdit());
      assertFalse(history.canUndo());
      assertTrue(history.canRedo());
      assertEquals("preview", history.cancelEdit());
      assertFalse(preview.commit("preview"));
      assertEquals("original", history.redo("older", ignored -> {}));
   }

   @Test
   void pendingGestureRejectsPreviewRollbackEvenWhenGeometryMatches() {
      var history = new HudLayoutHistory<String>(100);
      var preview = new HudLayoutPreview<>("original", "preview", history);
      history.beginEdit("preview");
      assertNull(preview.cancel("preview"));
      assertTrue(history.hasPendingEdit());
      assertEquals("preview", history.cancelEdit());
      assertNull(preview.cancel("preview"));
      assertFalse(history.canUndo());
   }

   @Test
   void clearingHistoryRevokesOldPreviewsEvenIfGeometryReturnsToTheSameValue() {
      var history = new HudLayoutHistory<String>(100);
      history.record("old");
      var confirm = new HudLayoutPreview<>("before", "preview", history);
      var discard = new HudLayoutPreview<>("before", "preview", history);
      history.clear();
      assertFalse(history.canUndo());
      assertFalse(history.canRedo());
      assertFalse(confirm.commit("preview"));
      assertNull(discard.cancel("preview"));
      assertFalse(history.canUndo());
      assertTrue(new HudLayoutPreview<>("before", "preview", history).commit("preview"));
      assertEquals("before", history.undo("preview", ignored -> {}));
   }

   @Test
   void commitIsOneHistoryEditAndCancelPreservesAnExternalChange() {
      var history = new HudLayoutHistory<String>(100);
      var preview = new HudLayoutPreview<>("before", "preview", history);
      assertTrue(preview.commit("preview"));
      assertEquals("before", history.undo("preview", ignored -> {}));
      assertNull(preview.cancel("preview"));
      var replaced = new HudLayoutPreview<>("before", "preview", history);
      assertNull(replaced.cancel("external"));
      assertEquals("before", new HudLayoutPreview<>("before", "preview", history).cancel("preview"));
   }
}
