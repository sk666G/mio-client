package dev.schizo.client.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Reads boolean values without treating arbitrary strings or numbers as false. */
public final class JsonBoolean {
   private JsonBoolean() {
   }

   public static boolean read(JsonElement value) {
      if (value instanceof JsonPrimitive primitive) {
         if (primitive.isBoolean()) return primitive.getAsBoolean();
         if (primitive.isString()) {
            String text = primitive.getAsString();
            if ("true".equalsIgnoreCase(text)) return true;
            if ("false".equalsIgnoreCase(text)) return false;
         }
      }
      throw new IllegalArgumentException("Expected a boolean value");
   }
}
