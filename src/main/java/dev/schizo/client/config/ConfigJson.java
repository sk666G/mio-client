package dev.schizo.client.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;

/** Strict, unambiguous JSON documents for configuration and preset persistence. */
public final class ConfigJson {
   private static final int MAX_DEPTH = 128;

   private ConfigJson() {
   }

   public static JsonObject parseObject(String text) {
      if (text == null) throw new IllegalArgumentException("Configuration JSON is missing");
      try (JsonReader reader = new JsonReader(new StringReader(text))) {
         reader.setStrictness(Strictness.STRICT);
         if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            throw new IllegalArgumentException("Configuration JSON must contain an object");
         }
         JsonObject result = readValue(reader, 0).getAsJsonObject();
         if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw new IllegalArgumentException("Configuration JSON contains trailing content");
         }
         return result;
      } catch (IOException | IllegalStateException | com.google.gson.JsonParseException failure) {
         throw new IllegalArgumentException("Invalid configuration JSON", failure);
      }
   }

   private static JsonElement readValue(JsonReader reader, int depth) throws IOException {
      if (depth > MAX_DEPTH) {
         throw new IllegalArgumentException("Configuration JSON exceeds its nesting limit");
      }
      return switch (reader.peek()) {
         case BEGIN_OBJECT -> {
            JsonObject object = new JsonObject();
            reader.beginObject();
            while (reader.hasNext()) {
               String name = checkedString(reader.nextName());
               if (object.has(name)) {
                  throw new IllegalArgumentException("Configuration JSON contains a duplicate object member");
               }
               object.add(name, readValue(reader, depth + 1));
            }
            reader.endObject();
            yield object;
         }
         case BEGIN_ARRAY -> {
            JsonArray array = new JsonArray();
            reader.beginArray();
            while (reader.hasNext()) array.add(readValue(reader, depth + 1));
            reader.endArray();
            yield array;
         }
         case STRING -> new JsonPrimitive(checkedString(reader.nextString()));
         // The already-classified numeric token retains Gson's exact numeric representation.
         case NUMBER -> JsonParser.parseReader(reader);
         case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
         case NULL -> {
            reader.nextNull();
            yield JsonNull.INSTANCE;
         }
         default -> throw new IllegalArgumentException("Unexpected configuration JSON token");
      };
   }

   private static String checkedString(String value) {
      for (int i = 0; i < value.length(); i++) {
         char ch = value.charAt(i);
         if (Character.isHighSurrogate(ch)) {
            if (++i >= value.length() || !Character.isLowSurrogate(value.charAt(i))) {
               throw new IllegalArgumentException("Configuration JSON contains malformed Unicode");
            }
         } else if (Character.isLowSurrogate(ch)) {
            throw new IllegalArgumentException("Configuration JSON contains malformed Unicode");
         }
      }
      return value;
   }
}
