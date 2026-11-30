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
   void canceledGestureRestorationFailurePreservesHistoryAfterRecovery() {
      var history = new HudLayoutHistory<String>(10);
      history.record("original");
      history.undo("edited", ignored -> {});
      history.beginEdit("original");
      var live = new java.util.concurrent.atomic.AtomicReference<>("drag");
      var failure = new IllegalStateException("restore failed");
      var before = history.cancelEdit();
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         history.restoreCancellation(before, live.get(), target -> {
            live.set(target);
            if (target.equals("original")) throw failure;
         })));
      assertEquals("drag", live.get());
      assertFalse(history.hasPendingEdit());
      assertTrue(history.canRedo());
   }

   @Test
   void doubleCancellationFailureRetiresUncertainHistoryAndPreservesBothErrors() {
      var history = new HudLayoutHistory<String>(10);
      history.record("older");
      var failure = new IllegalStateException("restore failed");
      var rollback = new IllegalStateException("rollback failed");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         history.restoreCancellation("original", "current", target -> {
            throw target.equals("original") ? failure : rollback;
         })));
      assertArrayEquals(new Throwable[]{rollback}, failure.getSuppressed());
      assertFalse(history.canUndo());
      assertFalse(history.canRedo());
      history.record("new");
      assertTrue(history.canUndo());
   }

   @Test
   void cancellationRejectsReentrantHistoryMutationAndRecovers() {
      var history = new HudLayoutHistory<String>(10);
      history.record("older");
      var live = new java.util.concurrent.atomic.AtomicReference<>("current");
      assertThrows(IllegalStateException.class, () ->
         history.restoreCancellation("original", live.get(), target -> {
            live.set(target);
            if (target.equals("original")) history.clear();
         }));
      assertEquals("current", live.get());
      assertTrue(history.canUndo());
   }

   @Test
   void rejectsAnInvalidCapacity() {
      assertThrows(IllegalArgumentException.class, () -> new HudLayoutHistory<>(0));
   }
}
