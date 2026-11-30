/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.settings;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.Collection;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

public final class RegistrySetSetting<E> extends SetSetting<E> {
   private final Registry<E> registry;
   // Entries from temporarily unavailable content packs remain part of the persisted selection.
   private final Set<Identifier> unresolved = new LinkedHashSet<>();

   @SafeVarargs
   public RegistrySetSetting(String name, Registry<E> entryRegistry, E... defaultEntries) {
      super(name, defaultEntries);
      this.registry = entryRegistry;
   }

   @SafeVarargs
   public RegistrySetSetting(String name, Registry<E> entryRegistry, Predicate<? super Set<E>> visibility, E... defaultEntries) {
      super(name, visibility, defaultEntries);
      this.registry = entryRegistry;
   }

   @Override
   public E parseEntry(String text) {
      Registry<E> lookupRegistry = this.registry;
      Identifier identifier = Identifier.parse(text);
      Optional<Reference<E>> holder = lookupRegistry.get(identifier);
      return holder.map(Reference::value).orElse(null);
   }

   @Override
   public Collection<E> getAvailableEntries() {
      return this.registry.stream().toList();
   }

   /**
    * Validates serialized identifiers without requiring that optional content packs
    * are currently installed. Unknown but well-formed identifiers remain compatible.
    */
   public void validateForLoad(JsonElement json) {
      if (json == null || !json.isJsonArray()) {
         throw new IllegalArgumentException("Registry-set configuration must be a JSON array");
      }
      JsonArray array = json.getAsJsonArray();
      for (int index = 0; index < array.size(); index++) {
         JsonElement element = array.get(index);
         if (element == null || !element.isJsonPrimitive()
            || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Registry-set entry at index " + index + " must be a string");
         }
         try {
            Identifier.parse(element.getAsString());
         } catch (RuntimeException invalidIdentifier) {
            throw new IllegalArgumentException("Invalid registry-set identifier at index " + index, invalidIdentifier);
         }
      }
   }

   @Override
   public void fromJson(JsonElement json) {
      if (json == null || !json.isJsonArray()) {
         throw new IllegalArgumentException("Registry-set configuration must be a JSON array");
      }

      Set<E> loaded = new ObjectOpenHashSet<>();
      Set<Identifier> unavailable = new LinkedHashSet<>();
      JsonArray array = json.getAsJsonArray();
      for (JsonElement element : array) {
         if (element == null
            || !element.isJsonPrimitive()
            || !element.getAsJsonPrimitive().isString()) {
            continue;
         }

         try {
            Identifier identifier = Identifier.parse(element.getAsString());
            Optional<Reference<E>> holder = this.registry.get(identifier);
            if (holder.isPresent()) {
               loaded.add(holder.get().value());
            } else {
               unavailable.add(identifier);
            }
         } catch (RuntimeException invalidIdentifier) {
            // Skip only the malformed entry; publish the remaining valid set atomically.
         }
      }

      Set<E> values = this.getValue();
      values.clear();
      values.addAll(loaded);
      this.unresolved.clear();
      this.unresolved.addAll(unavailable);
   }

   @Override
   public JsonElement toJson() {
      JsonArray result = super.toJson().getAsJsonArray();
      for (Identifier identifier : this.unresolved) {
         Optional<Reference<E>> resolved = this.registry.get(identifier);
         if (resolved.isEmpty() || !this.getValue().contains(resolved.get().value())) {
            result.add(identifier.toString());
         }
      }
      return result;
   }

   @Override
   public void reset() {
      super.reset();
      this.unresolved.clear();
   }

   public void modifyEntries(Consumer<Set<E>> editor) {
      Set<E> values = this.getValue();
      editor.accept(new AbstractSet<>() {
         @Override public Iterator<E> iterator() { return values.iterator(); }
         @Override public int size() { return values.size(); }
         @Override public boolean add(E value) { return values.add(value); }
         @Override public boolean remove(Object value) { return values.remove(value); }
         @Override public void clear() {
            values.clear();
            unresolved.clear();
         }
      });
      this.runChangeCallback();
   }

   @Override
   public String formatEntry(E entry) {
      Registry<E> entryRegistry = this.registry;
      Identifier identifier = entryRegistry.getKey(entry);
      if (identifier == null) {
         return null;
      }

      return identifier.toShortLanguageKey();
   }

   public Registry<E> getRegistry() {
      return this.registry;
   }
}
