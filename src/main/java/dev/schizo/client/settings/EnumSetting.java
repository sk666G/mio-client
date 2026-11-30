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
import com.google.gson.JsonPrimitive;
import dev.schizo.client.config.EnumJsonConverter;
import dev.schizo.client.utils.ExperimentalFeatures;
import java.util.function.Predicate;

public final class EnumSetting<E extends Enum<E> & NamedEntry> extends Setting<E> implements CyclingTextSetting {
   private final EnumJsonConverter<E> converter;

   public EnumSetting(String name, E defaultValue, Predicate<? super E> visibility) {
      super(name, defaultValue, visibility);
      this.converter = new EnumJsonConverter<>(defaultValue.getDeclaringClass());
      if (!((Object)defaultValue instanceof NamedEntry)) {
         throw new IllegalArgumentException();
      }
   }

   public EnumSetting(String name, E defaultValue) {
      super(name, defaultValue);
      this.converter = new EnumJsonConverter<>(defaultValue.getDeclaringClass());
      if (!((Object)defaultValue instanceof NamedEntry)) {
         throw new IllegalArgumentException();
      }
   }

   @Override
   public boolean matchesText(String text) {
      return this.toJson().getAsString().equalsIgnoreCase(text);
   }

   @Override
   public void validateForLoad(JsonElement json) {
      if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
         throw new IllegalArgumentException("Enum setting must be a string");
      }
      String requested = json.getAsString();
      for (E candidate : this.getValue().getDeclaringClass().getEnumConstants()) {
         if (candidate instanceof NamedEntry namedCandidate
            && !ExperimentalFeatures.isEnumConstantHidden(candidate)
            && requested.equalsIgnoreCase(namedCandidate.getName())) {
            return;
         }
      }
      throw new IllegalArgumentException("Unsupported enum value for " + this.getConfigName());
   }

   @Override
   public void fromJson(JsonElement json) {
      EnumJsonConverter<E> converter = this.converter;
      this.setValue(converter.fromJson(json));
   }

   @Override
   public JsonElement toJson() {
      EnumJsonConverter<E> converter = this.converter;
      E value = this.getValue();
      return converter.toJson(value);
   }

   @Override
   public void setValueFromText(String text) {
      this.fromJson(new JsonPrimitive(text));
   }

   @Override
   public void parseValue(String text) {
      CyclingTextSetting.super.parseValue(text);
   }
}
