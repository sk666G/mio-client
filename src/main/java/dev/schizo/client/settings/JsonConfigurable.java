/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.settings;

import com.google.gson.JsonElement;

public interface JsonConfigurable {
   void fromJson(JsonElement json);

   /**
    * Validate an on-disk document before applying it. Implementations with a
    * tolerant direct fromJson contract can reject unsupported disk documents
    * here so the configuration manager preserves their original contents.
    * This hook must not mutate live state.
    */
   default void validateForLoad(JsonElement json) {
   }

   JsonElement toJson();

   default String getConfigName() {
      return "";
   }
}
