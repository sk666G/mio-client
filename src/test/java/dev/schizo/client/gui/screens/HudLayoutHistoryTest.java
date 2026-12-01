package dev.schizo.client.gui.screens;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HudLayoutHistoryTest {
   @Test
   void restoresPreviousStatesAndSupportsRedo() {
      HudLayoutHistory<String> history = new HudLayoutHistory<>(10);

      history.record("A");
      assertEquals("A", history.undo("B", ignored -> {}));
      assertTrue(history.canRedo());
      assertFalse(history.canUndo());

      assertEquals("B", history.redo("A", ignored -> {}));
      assertTrue(history.canUndo());
      assertFalse(history.canRedo());
   }

   @Test
   void recordingANewEditDiscardsTheRedoBranch() {
      HudLayoutHistory<String> history = new HudLayoutHistory<>(10);

      history.record("A");
      assertEquals("A", history.undo("B", ignored -> {}));
      history.record("A");
      assertFalse(history.canRedo());
      assertNull(history.redo("B", ignored -> {}));
   }

   @Test
   void keepsOnlyTheMostRecentStatesWithinCapacity() {
      HudLayoutHistory<String> history = new HudLayoutHistory<>(2);
      history.record("A");
      history.record("B");
      history.record("C");

      assertEquals("C", history.undo("D", ignored -> {}));
      assertEquals("B", history.undo("C", ignored -> {}));
      assertNull(history.undo("B", ignored -> {}));
   }

   @Test
   void dragAndResizeEachCreateOneUndoStepAndCanBeReplayed() {
      var history = new HudLayoutHistory<String>(10);
      history.beginEdit("original");
      history.beginEdit("mid-drag");
      history.finishEdit("snapped");
      history.beginEdit("snapped");
      history.finishEdit("resized");
      assertEquals("snapped", history.undo("resized", ignored -> {}));
      assertEquals("original", history.undo("snapped", ignored -> {}));
      assertFalse(history.canUndo());
      assertEquals("snapped", history.redo("original", ignored -> {}));
      assertEquals("resized", history.redo("snapped", ignored -> {}));
   }

   @Test
   void cancelOrNoOpAfterUndoPreservesRedo() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      assertEquals("original", history.undo("edited", ignored -> {}));
      history.beginEdit("original");
      assertEquals("original", history.cancelEdit());
      history.finishEdit("discarded");
      history.beginEdit("original");
      history.finishEdit("original");
      assertFalse(history.canUndo());
      assertEquals("edited", history.redo("original", ignored -> {}));
   }

   @Test
   void historyRestorationCannotConsumeAnUnfinishedGesture() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      history.undo("edited", ignored -> {});
      history.beginEdit("original");
      var live = new java.util.concurrent.atomic.AtomicReference<>("drag-preview");
      assertThrows(IllegalStateException.class, () -> history.undo(live.get(), live::set));
      assertThrows(IllegalStateException.class, () -> history.redo(live.get(), live::set));
      assertEquals("drag-preview", live.get());
      assertTrue(history.hasPendingEdit());
      assertTrue(history.canRedo());
      live.set(history.cancelEdit());
      assertEquals("original", live.get());
      assertEquals("edited", history.redo(live.get(), live::set));
      assertEquals("edited", live.get());
   }

   @Test
   void failedUndoRollsBackLiveStateAndPreservesBothHistoryBranches() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      var live = new java.util.concurrent.atomic.AtomicReference<>("edited");
      var failure = new IllegalStateException("restore failed");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         history.undo(live.get(), target -> {
            live.set(target);
            if (target.equals("original")) throw failure;
         })));
      assertEquals("edited", live.get());
      assertTrue(history.canUndo());
      assertFalse(history.canRedo());
      assertEquals("original", history.undo(live.get(), live::set));
      assertEquals("original", live.get());
      assertTrue(history.canRedo());
   }

   @Test
   void failedRedoCanBeRetriedAndPreservesOriginalFailure() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      var live = new java.util.concurrent.atomic.AtomicReference<>("edited");
      history.undo(live.get(), live::set);
      var failure = new IllegalStateException("redo failed");
      var rollback = new IllegalStateException("rollback failed");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         history.redo(live.get(), target -> {
            live.set(target);
            throw target.equals("edited") ? failure : rollback;
         })));
      assertArrayEquals(new Throwable[]{rollback}, failure.getSuppressed());
      assertEquals("original", live.get());
      assertFalse(history.canUndo());
      assertTrue(history.canRedo());
      assertEquals("edited", history.redo(live.get(), live::set));
      assertEquals("edited", live.get());
   }

   @Test
   void reentrantHistoryMutationIsRejectedWithoutConsumingTheEntry() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      assertThrows(IllegalStateException.class, () ->
         history.undo("edited", target -> {
            if (target.equals("original")) history.clear();
         }));
      assertTrue(history.canUndo());
      assertFalse(history.canRedo());
      assertEquals("original", history.undo("edited", ignored -> {}));
   }

   @Test
   void detachedDraftIsSupersededWithoutDiscardingHistory() {
      var history = new HudLayoutHistory<String>(10);
      history.record("previous");
      Object position = history.beginDraft();
      assertTrue(history.ownsDraft(position));
      Object scale = history.beginDraft();
      assertFalse(history.ownsDraft(position));
      assertTrue(history.ownsDraft(scale));
      assertTrue(history.canUndo());
      assertFalse(history.canRedo());
   }

   @Test
   void detachedDraftCannotRegainAuthorityAfterUndoRedoRoundTrip() {
      var history = new HudLayoutHistory<String>(10);
      history.record("previous");
      Object draft = history.beginDraft();
      assertEquals("previous", history.undo("current", ignored -> {}));
      assertEquals("current", history.redo("previous", ignored -> {}));
      assertFalse(history.ownsDraft(draft));
      assertTrue(history.ownsDraft(history.beginDraft()));
   }

   @Test
   void canceledGestureAndRegistryChangesInvalidateDetachedDraft() {
      var history = new HudLayoutHistory<String>(10);
      Object draft = history.beginDraft();
      history.beginEdit("current");
      assertFalse(history.ownsDraft(draft));
      history.cancelEdit();
      assertFalse(history.ownsDraft(draft));
      Object replacement = history.beginDraft();
      history.clear();
      assertFalse(history.ownsDraft(replacement));
   }

   @Test
   void previewAndPropertyDraftCannotBothOwnLayout() {
      var history = new HudLayoutHistory<String>(10);
      Object property = history.beginDraft();
      var preview = new HudLayoutPreview<>("before", "current", history);
      assertFalse(history.ownsDraft(property));
      Object replacement = history.beginDraft();
      assertNull(preview.cancel("current"));
      assertTrue(history.ownsDraft(replacement));
   }

   @Test
   void cannotOpenDetachedDraftUntilGestureHasEnded() {
      var history = new HudLayoutHistory<String>(10);
      Object previous = history.beginDraft();
      history.beginEdit("original");
      assertThrows(IllegalStateException.class, history::beginDraft);
      assertThrows(IllegalStateException.class, () -> new HudLayoutPreview<>("original", "preview", history));
      assertTrue(history.hasPendingEdit());
      assertEquals("original", history.cancelEdit());
      assertFalse(history.ownsDraft(previous));
      assertFalse(history.canUndo());
      assertTrue(history.ownsDraft(history.beginDraft()));
   }

   @Test
   void rejectedDraftDuringNoOpGestureDoesNotConsumeRedo() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      history.undo("edited", ignored -> {});
      history.beginEdit("original");
      assertThrows(IllegalStateException.class, history::beginDraft);
      history.finishEdit("original");
      assertTrue(history.canRedo());
      assertEquals("edited", history.redo("original", ignored -> {}));
      assertTrue(history.ownsDraft(history.beginDraft()));
   }

   @Test
   void failedCancellationKeepsOriginalSnapshotAndRedoUntilRetrySucceeds() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      history.undo("edited", ignored -> {});
      history.beginEdit("original");
      var live = new java.util.concurrent.atomic.AtomicReference<>("dragged");
      var failure = new IllegalStateException("restore failed");
      assertSame(failure, assertThrows(IllegalStateException.class, () -> history.cancelEdit(target -> {
         live.set("partially restored");
         throw failure;
      })));
      assertTrue(history.hasPendingEdit());
      assertTrue(history.canRedo());
      assertFalse(history.canUndo());
      assertThrows(IllegalStateException.class, history::beginDraft);
      history.cancelEdit(live::set);
      assertEquals("original", live.get());
      assertFalse(history.hasPendingEdit());
      assertEquals("edited", history.redo(live.get(), live::set));
   }

   @Test
   void cancellationRejectsReentrantHistoryChangesAndCanBeRetried() {
      var history = new HudLayoutHistory<String>(10);
      history.beginEdit("original");
      assertThrows(IllegalStateException.class, () -> history.cancelEdit(target -> history.clear()));
      assertTrue(history.hasPendingEdit());
      history.cancelEdit(target -> assertEquals("original", target));
      assertFalse(history.hasPendingEdit());
      history.cancelEdit(target -> fail("No pending snapshot to restore"));
   }

   @Test
   void derivedGeometryDoesNotCreateHistoryOrConsumeRedo() {
      record State(int anchor, int derivedX, int scale) {}
      var history = new HudLayoutHistory<State>(10,
         (a,b) -> a.anchor() == b.anchor() && a.scale() == b.scale());
      var original = new State(1,20,100);
      var resized = new State(1,30,125);
      history.record(original);
      assertEquals(original, history.undo(resized, ignored -> {}));
      history.beginEdit(original);
      history.finishEdit(new State(1,25,100));
      assertFalse(history.hasPendingEdit());
      assertFalse(history.canUndo());
      assertTrue(history.canRedo());
      assertEquals(resized, history.redo(new State(1,25,100), ignored -> {}));
      history.beginEdit(resized);
      history.finishEdit(new State(2,30,125));
      assertEquals(resized, history.undo(new State(2,30,125), ignored -> {}));
   }

   @Test
   void invalidComparisonDoesNotDiscardPendingEdit() {
      var history = new HudLayoutHistory<String>(10, (a,b) -> { throw new IllegalStateException("comparison failed"); });
      history.beginEdit("before");
      assertThrows(IllegalStateException.class, () -> history.finishEdit("after"));
      assertTrue(history.hasPendingEdit());
      assertEquals("before", history.cancelEdit());
      assertFalse(history.canUndo());
   }

   @Test
   void rejectsAnInvalidCapacity() {
      assertThrows(IllegalArgumentException.class, () -> new HudLayoutHistory<>(0));
   }
}
