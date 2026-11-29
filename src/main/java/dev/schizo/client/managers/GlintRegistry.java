/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.managers;

import dev.schizo.client.ClientContext;
import dev.schizo.client.settings.JsonConfigurable;
import dev.schizo.client.settings.NamedEntry;
import dev.schizo.client.settings.RegistrySetSetting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

public class GlintRegistry implements JsonConfigurable {
   private final RegistrySetSetting<Item> neverItems;
   private final RegistrySetSetting<Item> alwaysItems;

   public GlintRegistry() {

      this.neverItems = new RegistrySetSetting<>(
         "Never", BuiltInRegistries.ITEM
      );

      this.alwaysItems = new RegistrySetSetting<>(
         "Always", BuiltInRegistries.ITEM
      );
   }

   @Override
   public void validateForLoad(JsonElement element) {
      if (!(element instanceof JsonObject object)) {
         throw new IllegalArgumentException("Glint configuration must be a JSON object");
      }
      if (object.has("never")) {
         this.neverItems.validateForLoad(object.get("never"));
      }
      if (object.has("always")) {
         this.alwaysItems.validateForLoad(object.get("always"));
      }
   }

   @Override
   public void fromJson(JsonElement element) {
      if (!(element instanceof JsonObject object)) {
         throw new IllegalArgumentException("Glint configuration must be a JSON object");
      }

      JsonElement neverValue = object.get("never");
      JsonElement alwaysValue = object.get("always");
      if ((neverValue != null && !neverValue.isJsonArray())
         || (alwaysValue != null && !alwaysValue.isJsonArray())) {
         throw new IllegalArgumentException("Glint configuration lists must be JSON arrays");
      }

      if (neverValue != null) {
         this.neverItems.fromJson(neverValue);
      }
      if (alwaysValue != null) {
         this.alwaysItems.fromJson(alwaysValue);
      }
   }

   @Override
   public JsonElement toJson() {
      JsonObject object = new JsonObject();
      JsonElement neverValue = this.neverItems.toJson();
      object.add("never", neverValue);
      JsonElement alwaysValue = this.alwaysItems.toJson();
      object.add("always", alwaysValue);
      return object;
   }

   @Override
   public String getConfigName() {

      return "glint.json";
   }

   public static GlintRegistry.GlintMode getOverride(
      Item item
   ) {
      GlintRegistry registry = ClientContext.glintRegistry;
      if (registry == null) {
         return null;
      }

      RegistrySetSetting<Item> neverSetting = registry.neverItems;
      if ((neverSetting.getValue()).contains(item)) {
         return GlintRegistry.GlintMode.NEVER;
      }

      RegistrySetSetting<Item> alwaysSetting = registry.alwaysItems;
      return (alwaysSetting.getValue()).contains(item) ? GlintRegistry.GlintMode.ALWAYS : null;
   }

   public boolean toggle(
      Item item, GlintRegistry.GlintMode mode
   ) {
      RegistrySetSetting<Item> selectedItems = this.getItems(mode);
      boolean wasSelected = (selectedItems.getValue()).contains(item);
      RegistrySetSetting<Item> neverSetting = this.neverItems;
      (neverSetting.getValue()).removeIf((Predicate<Item>)configuredItem -> configuredItem.equals(item));
      RegistrySetSetting<Item> alwaysSetting = this.alwaysItems;
      (alwaysSetting.getValue()).removeIf((Predicate<Item>)configuredItem -> configuredItem.equals(item));
      if (!wasSelected) {
         RegistrySetSetting<Item> additionItems = this.getItems(mode);
         (additionItems.getValue()).add(item);
      }

      return !wasSelected;
   }

   public RegistrySetSetting<Item> getItems(GlintRegistry.GlintMode mode) {
      return mode == GlintRegistry.GlintMode.ALWAYS
         ? this.alwaysItems
         : this.neverItems;
   }

   public enum GlintMode implements NamedEntry {
      NEVER("never"),
      ALWAYS("always");

      private final String name;

      @Override
      public String getName() {
         return this.name;
      }

      GlintMode(String name) {
         this.name = name;
      }
   }
}
