package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudLayoutPreviewTest {
   private record Layout(String anchor, float size, float derivedX) {}

   private static <T> T cancelTarget(HudLayoutPreview<T> preview, T current) {
      var restored = new java.util.concurrent.atomic.AtomicReference<T>();
      preview.cancel(current, restored::set);
      return restored.get();
   }

   @Test
   void renderDerivedGeometryDoesNotRevokePreviewOwnershipOrCreateNoOpHistory() {
      var before = new Layout("right", 1, 100);
      var previewed = new Layout("right", 2, 100);
      java.util.function.BiPredicate<Layout, Layout> editableFields = (a, b) -> a.anchor().equals(b.anchor()) && a.size() == b.size();
      var history = new HudLayoutHistory<Layout>(100);
      assertEquals(before, cancelTarget(new HudLayoutPreview<>(before, previewed, history, editableFields), new Layout("right", 2, 80)));
      assertNull(cancelTarget(new HudLayoutPreview<>(before, previewed, history, editableFields), new Layout("left", 2, 80)));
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
      assertNull(cancelTarget(preview, "preview"));
      assertTrue(history.hasPendingEdit());
      assertEquals("preview", history.cancelEdit());
      assertNull(cancelTarget(preview, "preview"));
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
      assertNull(cancelTarget(discard, "preview"));
      assertFalse(history.canUndo());
      assertTrue(new HudLayoutPreview<>("before", "preview", history).commit("preview"));
      assertEquals("before", history.undo("preview", ignored -> {}));
   }

   @Test
   void newestPreviewExclusivelyOwnsEquivalentGeometry() {
      var history = new HudLayoutHistory<String>(100);
      var older = new HudLayoutPreview<>("original", "preview", history);
      var newer = new HudLayoutPreview<>("preview", "preview", history);
      assertNull(cancelTarget(older, "preview"));
      assertTrue(newer.commit("preview"));
      assertFalse(history.canUndo());
   }

   @Test
   void supersededConfirmationCannotCreateHistoryOrRevokeNewerPreview() {
      var history = new HudLayoutHistory<String>(100);
      var older = new HudLayoutPreview<>("original", "preview", history);
      var newer = new HudLayoutPreview<>("intermediate", "preview", history);
      assertFalse(older.commit("preview"));
      assertTrue(newer.commit("preview"));
      assertEquals("intermediate", history.undo("preview", ignored -> {}));
      assertFalse(history.canUndo());
   }

   @Test
   void completedOrCanceledGestureRevokesPreviewEvenWhenGeometryReturns() {
      var history = new HudLayoutHistory<String>(100);
      var older = new HudLayoutPreview<>("original", "preview", history);
      history.beginEdit("preview");
      history.finishEdit("other");
      history.beginEdit("other");
      history.finishEdit("preview");
      assertNull(cancelTarget(older, "preview"));
      var newer = new HudLayoutPreview<>("other", "preview", history);
      history.beginEdit("preview");
      assertEquals("preview", history.cancelEdit());
      assertFalse(newer.commit("preview"));
      assertEquals("other", history.undo("preview", ignored -> {}));
   }

   @Test
   void undoRedoRoundTripDoesNotRevivePreviewAuthority() {
      var history = new HudLayoutHistory<String>(100);
      history.record("original");
      var preview = new HudLayoutPreview<>("original", "preview", history);
      assertEquals("original", history.undo("preview", ignored -> {}));
      assertEquals("preview", history.redo("original", ignored -> {}));
      assertNull(cancelTarget(preview, "preview"));
      assertTrue(history.canUndo());
   }

   @Test
   void failedCancellationRecoversCurrentGeometryAndRetiresHandle() {
      var history = new HudLayoutHistory<String>(100);
      history.record("older");
      var preview = new HudLayoutPreview<>("original", "preview", history);
      var live = new java.util.concurrent.atomic.AtomicReference<>("preview");
      var failure = new IllegalStateException("partial restoration");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         preview.cancel(live.get(), target -> {
            live.set(target);
            if (target.equals("original")) throw failure;
         })));
      assertEquals("preview", live.get());
      assertFalse(preview.cancel(live.get(), ignored -> fail("retired preview restored")));
      assertTrue(history.canUndo());
      assertEquals("older", history.undo(live.get(), live::set));
   }

   @Test
   void staleCancellationNeverInvokesRestoreCallback() {
      var history = new HudLayoutHistory<String>(100);
      var older = new HudLayoutPreview<>("original", "preview", history);
      var newer = new HudLayoutPreview<>("intermediate", "preview", history);
      assertFalse(older.cancel("preview", ignored -> fail("stale restore")));
      assertTrue(newer.cancel("preview", target -> assertEquals("intermediate", target)));
   }

   @Test
   void commitIsOneHistoryEditAndCancelPreservesAnExternalChange() {
      var history = new HudLayoutHistory<String>(100);
      var preview = new HudLayoutPreview<>("before", "preview", history);
      assertTrue(preview.commit("preview"));
      assertEquals("before", history.undo("preview", ignored -> {}));
      assertNull(cancelTarget(preview, "preview"));
      var replaced = new HudLayoutPreview<>("before", "preview", history);
      assertNull(cancelTarget(replaced, "external"));
      assertEquals("before", cancelTarget(new HudLayoutPreview<>("before", "preview", history), "preview"));
   }
}
