package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.render.RenderState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class RenderStateManagerTest {
   @AfterEach
   void clearRegisteredStates() {
      RenderStateManager.reset();
   }

   @Test
   void clearsRegisteredStatesWhenDrawThrows() {
      IllegalStateException expected = new IllegalStateException("render failed");
      RenderState state = entering -> {};

      IllegalStateException actual = assertThrows(
         IllegalStateException.class,
         () -> RenderStateManager.runWithStates(
            () -> {
               assertTrue(RenderStateManager.isActive());
               throw expected;
            },
            state
         )
      );

      assertSame(expected, actual);
      assertFalse(RenderStateManager.isActive());
   }

   @Test
   void clearsRegisteredStatesAfterSuccessfulDraw() {
      RenderState state = entering -> {};

      RenderStateManager.runWithStates(
         () -> assertTrue(RenderStateManager.isActive()),
         state
      );

      assertFalse(RenderStateManager.isActive());
   }

   @Test
   void restoresEnteredStatesInReverseOrderWhenSubmissionThrows() {
      var order = new java.util.ArrayList<String>();
      RenderState first = entering -> order.add(entering ? "first+" : "first-");
      RenderState second = entering -> order.add(entering ? "second+" : "second-");
      IllegalStateException expected = new IllegalStateException("submission");
      assertSame(expected, assertThrows(IllegalStateException.class, () ->
         RenderStateManager.runWithStates(() ->
            RenderStateManager.drawWithRegistered(() -> { throw expected; }), first, second)));
      assertEquals(java.util.List.of("first+", "second+", "second-", "first-"), order);
      assertFalse(RenderStateManager.isActive());
   }

   @Test
   void retainsPrimaryFailureAndAttemptsAllCleanup() {
      var restored = new java.util.ArrayList<String>();
      var primary = new IllegalStateException("submission");
      var cleanup = new IllegalArgumentException("cleanup");
      RenderState first = entering -> { if (!entering) restored.add("first"); };
      RenderState second = entering -> { if (!entering) throw cleanup; };
      assertSame(primary, assertThrows(IllegalStateException.class, () ->
         RenderStateManager.runWithStates(() ->
            RenderStateManager.drawWithRegistered(() -> { throw primary; }), first, second)));
      assertEquals(java.util.List.of("first"), restored);
      assertArrayEquals(new Throwable[]{cleanup}, primary.getSuppressed());
   }
}
