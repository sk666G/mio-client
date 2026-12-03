package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class JsonStateTransactionTest {
   @Test
   void successfulApplyPublishesDesiredState() {
      AtomicReference<JsonObject> state = new AtomicReference<>(json("before"));

      JsonStateTransaction.apply(
         () -> state.get().deepCopy(),
         value -> state.set(value.getAsJsonObject().deepCopy()),
         json("after")
      );

      assertEquals("after", state.get().get("value").getAsString());
   }

   @Test
   void failedApplyRestoresPreviousSnapshot() {
      AtomicReference<JsonObject> state = new AtomicReference<>(json("before"));
      AtomicInteger calls = new AtomicInteger();

      RuntimeException failure = assertThrows(RuntimeException.class, () ->
         JsonStateTransaction.apply(
            () -> state.get().deepCopy(),
            value -> {
               state.set(value.getAsJsonObject().deepCopy());
               if (calls.getAndIncrement() == 0) {
                  throw new IllegalStateException("apply failed");
               }
            },
            json("after")
         )
      );

      assertEquals("apply failed", failure.getMessage());
      assertEquals("before", state.get().get("value").getAsString());
      assertEquals(2, calls.get());
   }

   @Test
   void rollbackFailureIsSuppressedOnOriginalFailure() {
      AtomicInteger calls = new AtomicInteger();

      RuntimeException failure = assertThrows(RuntimeException.class, () ->
         JsonStateTransaction.apply(
            () -> json("before"),
            value -> {
               if (calls.getAndIncrement() == 0) {
                  throw new IllegalStateException("apply failed");
               }
               throw new IllegalArgumentException("rollback failed");
            },
            json("after")
         )
      );

      assertEquals(1, failure.getSuppressed().length);
      assertEquals("rollback failed", failure.getSuppressed()[0].getMessage());
   }

   @Test
   void assertionFailureDuringApplicationStillAttemptsRollback() {
      AtomicReference<JsonObject> state = new AtomicReference<>(json("before"));
      AtomicInteger calls = new AtomicInteger();
      AssertionError original = new AssertionError("apply failed");

      AssertionError thrown = assertThrows(AssertionError.class, () ->
         JsonStateTransaction.apply(
            state::get,
            value -> {
               state.set(value.getAsJsonObject());
               if (calls.getAndIncrement() == 0) throw original;
            },
            json("after")
         )
      );
      assertSame(original, thrown);
      assertEquals("before", state.get().get("value").getAsString());
      assertEquals(2, calls.get());
   }

   @Test
   void rollbackErrorDoesNotReplacePrimaryRuntimeFailure() {
      AtomicInteger calls = new AtomicInteger();
      IllegalStateException original = new IllegalStateException("apply failed");
      AssertionError rollback = new AssertionError("rollback failed");

      IllegalStateException thrown = assertThrows(IllegalStateException.class, () ->
         JsonStateTransaction.apply(
            () -> json("before"),
            value -> {
               if (calls.getAndIncrement() == 0) throw original;
               throw rollback;
            },
            json("after")
         )
      );
      assertSame(original, thrown);
      assertArrayEquals(new Throwable[] {rollback}, thrown.getSuppressed());
   }

   @Test
   void rollbackUsesDetachedSnapshotEvenWhenOriginalIsMutatedInPlace() {
      JsonObject live = json("before");
      AtomicInteger calls = new AtomicInteger();
      assertThrows(IllegalStateException.class, () ->
         JsonStateTransaction.apply(
            () -> live,
            value -> {
               live.addProperty("value", value.getAsJsonObject().get("value").getAsString());
               if (calls.getAndIncrement() == 0) throw new IllegalStateException("partial mutation");
            },
            json("after")
         )
      );
      assertEquals("before", live.get("value").getAsString());
   }

   @Test
   void repeatedFailureInstancePreservesOriginalDiagnostic() {
      IllegalStateException failure = new IllegalStateException("storage unavailable");
      AtomicInteger attempts = new AtomicInteger();

      RuntimeException thrown = assertThrows(RuntimeException.class, () ->
         JsonStateTransaction.apply(
            () -> json("before"),
            value -> {
               attempts.incrementAndGet();
               throw failure;
            },
            json("after")
         )
      );

      assertSame(failure, thrown);
      assertEquals(2, attempts.get());
      assertEquals(0, failure.getSuppressed().length);
   }

   @Test
   void desiredPayloadIsDefensivelyCopied() {
      JsonObject desired = json("after");

      JsonStateTransaction.apply(
         () -> json("before"),
         value -> value.getAsJsonObject().addProperty("value", "mutated"),
         desired
      );

      assertEquals("after", desired.get("value").getAsString());
   }

   @Test
   void rejectsMissingTransactionInputs() {
      JsonObject desired = json("after");
      assertThrows(IllegalArgumentException.class, () -> JsonStateTransaction.apply(null, value -> { }, desired));
      assertThrows(IllegalArgumentException.class, () -> JsonStateTransaction.apply(() -> json("before"), null, desired));
      assertThrows(IllegalArgumentException.class, () -> JsonStateTransaction.apply(() -> json("before"), value -> { }, null));
      assertThrows(IllegalStateException.class, () -> JsonStateTransaction.apply(() -> null, value -> { }, desired));
   }

   @Test
   void filteredApplicationUsesSeparateFullRollbackConsumer() {
      JsonObject live = json("before");
      live.addProperty("outsideFilter", "original");
      assertThrows(IllegalArgumentException.class, () -> JsonStateTransaction.apply(
         () -> live,
         value -> {
            live.addProperty("value", "partial");
            live.addProperty("outsideFilter", "changed");
            throw new IllegalArgumentException("rejected value");
         },
         snapshot -> {
            live.add("value", snapshot.getAsJsonObject().get("value"));
            live.add("outsideFilter", snapshot.getAsJsonObject().get("outsideFilter"));
         },
         json("after")
      ));
      assertEquals("before", live.get("value").getAsString());
      assertEquals("original", live.get("outsideFilter").getAsString());
   }

   private static JsonObject json(String value) {
      JsonObject object = new JsonObject();
      object.addProperty("value", value);
      return object;
   }
}
