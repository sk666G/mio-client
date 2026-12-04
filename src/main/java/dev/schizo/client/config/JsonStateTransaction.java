/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.config;

import com.google.gson.JsonElement;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Applies one JSON-backed live state object and attempts rollback if application fails. */
public final class JsonStateTransaction {
   private JsonStateTransaction() {
   }

   public static void apply(
      Supplier<JsonElement> snapshotSupplier,
      Consumer<JsonElement> applier,
      JsonElement desiredState
   ) {
      apply(snapshotSupplier, applier, applier, desiredState);
   }

   /** A filtered import can use a broader, unfiltered rollback snapshot. */
   public static void apply(
      Supplier<JsonElement> snapshotSupplier,
      Consumer<JsonElement> applier,
      Consumer<JsonElement> rollback,
      JsonElement desiredState
   ) {
      if (snapshotSupplier == null || applier == null || rollback == null || desiredState == null) {
         throw new IllegalArgumentException("JSON state transaction inputs must not be null");
      }

      JsonElement previousState = snapshotSupplier.get();
      if (previousState == null) {
         throw new IllegalStateException("JSON configurable did not provide a rollback snapshot");
      }
      previousState = previousState.deepCopy();
      JsonElement detachedDesired = desiredState.deepCopy();

      try {
         applier.accept(detachedDesired);
      } catch (RuntimeException | Error applyFailure) {
         try {
            rollback.accept(previousState);
         } catch (RuntimeException | Error rollbackFailure) {
            if (rollbackFailure != applyFailure) {
               applyFailure.addSuppressed(rollbackFailure);
            }
         }
         throw applyFailure;
      }
   }
}
