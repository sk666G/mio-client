package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class GlyphBatchOwnerTest {
   @Test
   void sameGenerationStartsOneBatchAndSubmitsOnce() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object();
      List<String> events = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
         batch.begin(atlas, value -> value == atlas, () -> events.add("start"), () -> events.add("discard"));
      }
      batch.flush(value -> value == atlas, () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("start", "submit"), events);
   }

   @Test
   void invalidatedAtlasIsNotSubmitted() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object old = new Object();
      List<String> events = new ArrayList<>();
      batch.begin(old, value -> true, () -> events.add("start"), () -> events.add("discard"));
      batch.flush(value -> false, () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("start", "discard"), events);
   }

   @Test
   void newAtlasDiscardsObsoleteGeometryBeforeStarting() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object old = new Object(), next = new Object();
      AtomicReference<Object> active = new AtomicReference<>(old);
      List<String> events = new ArrayList<>();
      batch.begin(old, value -> value == active.get(), () -> events.add("old"), () -> events.add("discard"));
      active.set(next);
      batch.begin(next, value -> value == active.get(), () -> events.add("new"), () -> events.add("discard"));
      batch.flush(value -> value == active.get(), () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("old", "discard", "new", "submit"), events);
   }

   @Test
   void submitFailurePreservesPrimaryExceptionAndClearsOwnership() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object();
      RuntimeException primary = new RuntimeException("submit");
      RuntimeException cleanup = new RuntimeException("discard");
      batch.begin(atlas, value -> true, () -> {}, () -> {});
      assertSame(primary, assertThrows(RuntimeException.class,
         () -> batch.flush(value -> true, () -> { throw primary; }, () -> { throw cleanup; })));
      assertArrayEquals(new Throwable[]{cleanup}, primary.getSuppressed());
      List<String> events = new ArrayList<>();
      batch.begin(atlas, value -> true, () -> events.add("start"), () -> events.add("discard"));
      assertEquals(List.of("start"), events);
   }

   @Test
   void inactiveRequestDoesNotReplaceExistingOwner() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object(), obsolete = new Object();
      List<String> events = new ArrayList<>();
      batch.begin(atlas, value -> value == atlas, () -> events.add("start"), () -> events.add("discard"));
      assertThrows(IllegalStateException.class, () -> batch.begin(obsolete, value -> value == atlas,
         () -> events.add("bad"), () -> events.add("discard")));
      batch.flush(value -> value == atlas, () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("start", "submit"), events);
   }

   @Test
   void unownedGeometryIsDiscardedInsteadOfSubmitted() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      List<String> events = new ArrayList<>();
      batch.flush(value -> true, () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("discard"), events);
   }

   @Test
   void externalDiscardClearsStaleOwnerBeforeSameGenerationBegins() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object();
      List<String> events = new ArrayList<>();
      batch.begin(atlas, value -> true, () -> events.add("start"), () -> events.add("unexpected discard"));
      batch.reconcile(false, () -> events.add("unexpected discard"));
      batch.begin(atlas, value -> true, () -> events.add("restart"), () -> events.add("unexpected discard"));
      batch.flush(value -> true, () -> events.add("submit"), () -> events.add("unexpected discard"));
      assertEquals(List.of("start", "restart", "submit"), events);
   }

   @Test
   void unownedNativeGeometryIsDiscardedBeforeAcquisition() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object();
      List<String> events = new ArrayList<>();
      batch.reconcile(true, () -> events.add("discard orphan"));
      batch.begin(atlas, value -> true, () -> events.add("start"), () -> events.add("unexpected discard"));
      batch.reconcile(true, () -> events.add("unexpected discard"));
      batch.begin(atlas, value -> true, () -> events.add("unexpected restart"), () -> events.add("unexpected discard"));
      batch.flush(value -> true, () -> events.add("submit"), () -> events.add("unexpected discard"));
      assertEquals(List.of("discard orphan", "start", "submit"), events);
   }

   @Test
   void explicitlyDiscardedBatchCannotBeSubmittedAndCanRestart() {
      GlyphBatchOwner<Object> batch = new GlyphBatchOwner<>();
      Object atlas = new Object();
      List<String> events = new ArrayList<>();
      batch.begin(atlas, value -> true, () -> events.add("first"), () -> events.add("discard"));
      batch.discard(() -> events.add("failed geometry"));
      batch.flush(value -> true, () -> events.add("unexpected submit"), () -> events.add("unowned"));
      batch.begin(atlas, value -> true, () -> events.add("second"), () -> events.add("discard"));
      batch.flush(value -> true, () -> events.add("submit"), () -> events.add("discard"));
      assertEquals(List.of("first", "failed geometry", "unowned", "second", "submit"), events);
   }
}
