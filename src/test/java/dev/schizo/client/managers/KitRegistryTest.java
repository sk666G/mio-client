package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.schizo.client.utils.inventory.Kit;
import org.junit.jupiter.api.Test;

class KitRegistryTest {
   @org.junit.jupiter.api.BeforeAll
   static void bootstrapMinecraftRegistries() {
      net.minecraft.SharedConstants.tryDetectVersion();
      net.minecraft.server.Bootstrap.bootStrap();
   }

   @Test
   void diskValidationProtectsDuplicateNamesAndSlots() {
      KitRegistry registry = new KitRegistry();
      Kit keep = new Kit("keep");
      assertTrue(registry.registerEntry(keep));
      JsonObject duplicateNames = new JsonObject();
      duplicateNames.add("Alpha", new JsonArray());
      duplicateNames.add("alpha", new JsonArray());
      var gate = new dev.schizo.client.config.ConfigurationSaveGate();
      assertThrows(IllegalArgumentException.class,
         () -> gate.loadAndProtectOnFailure("kits.json", () -> registry.validateForLoad(duplicateNames)));
      assertTrue(gate.isSaveSuspended("kits.json"));
      assertSame(keep, registry.findByName("keep").orElseThrow());

      JsonObject duplicateSlots = new JsonObject();
      JsonArray items = new JsonArray();
      for (String id : new String[]{"minecraft:stone", "minecraft:dirt"}) {
         JsonObject item = new JsonObject();
         item.addProperty("id", id);
         JsonObject slot = new JsonObject();
         slot.addProperty("slot", 2);
         slot.add("item", item);
         items.add(slot);
      }
      duplicateSlots.add("kit", items);
      assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(duplicateSlots));
      assertSame(keep, registry.findByName("keep").orElseThrow());
   }

   @Test
   void registrationUsesCaseInsensitiveNamesAndRejectsReservedCurrentKey() {
      KitRegistry registry = new KitRegistry();

      assertTrue(registry.registerEntry(new Kit("Crystal")));
      assertFalse(registry.registerEntry(new Kit("crystal")));
      assertFalse(registry.registerEntry(new Kit("current")));
      assertFalse(registry.registerEntry(new Kit("CURRENT")));
      assertEquals(1, registry.getRegistry().size());
      assertEquals("Crystal", registry.findByName("CRYSTAL").orElseThrow().getName());
   }

   @Test
   void reloadReplacesOldKitsAndCanonicalizesCurrentSelection() {
      KitRegistry registry = new KitRegistry();
      assertTrue(registry.registerEntry(new Kit("old")));
      registry.setCurrentKitName("old");

      JsonObject root = new JsonObject();
      root.addProperty("current", "ALPHA");
      root.add("Alpha", new JsonArray());
      root.add("Beta", new JsonArray());

      registry.fromJson(root);

      assertTrue(registry.findByName("old").isEmpty());
      assertEquals(2, registry.getRegistry().size());
      assertEquals("Alpha", KitRegistry.getCurrentKit(registry).getName());
   }

   @Test
   void reloadWithoutCurrentSelectionClearsStaleSelection() {
      KitRegistry registry = new KitRegistry();
      assertTrue(registry.registerEntry(new Kit("old")));
      registry.setCurrentKitName("old");

      JsonObject root = new JsonObject();
      root.add("new", new JsonArray());

      registry.fromJson(root);

      assertNull(KitRegistry.getCurrentKit(registry));
      assertFalse(registry.toJson().getAsJsonObject().has("current"));
   }

   @Test
   void unresolvedCurrentSelectionSurvivesRoundTripUntilKitIsAvailable() {
      KitRegistry registry = new KitRegistry();
      JsonObject input = new JsonObject();
      input.addProperty("current", "OptionalKit");
      registry.validateForLoad(input);
      registry.fromJson(input);
      assertNull(KitRegistry.getCurrentKit(registry));
      assertEquals("OptionalKit", registry.toJson().getAsJsonObject().get("current").getAsString());

      Kit available = new Kit("optionalkit");
      assertTrue(registry.registerEntry(available));
      assertSame(available, KitRegistry.getCurrentKit(registry));
   }

   @Test
   void renamePreservesItemsAndCurrentSelection() {
      KitRegistry registry = new KitRegistry();
      Kit kit = new Kit("tools");
      Kit.ItemDescriptor descriptor = new Kit.ItemDescriptor(123, "signature");
      kit.getItemsBySlot().put(5, descriptor);
      assertTrue(registry.registerEntry(kit));
      registry.setCurrentKitName("TOOLS");

      assertTrue(registry.renameKit(kit, "utility"));

      Kit renamed = registry.findByName("UTILITY").orElseThrow();
      assertSame(descriptor, renamed.getItemsBySlot().get(5));
      assertSame(renamed, KitRegistry.getCurrentKit(registry));
      assertTrue(registry.findByName("tools").isEmpty());
   }

   @Test
   void renameRejectsCollisionAndReservedNameWithoutRemovingOriginal() {
      KitRegistry registry = new KitRegistry();
      Kit first = new Kit("first");
      Kit second = new Kit("second");
      assertTrue(registry.registerEntry(first));
      assertTrue(registry.registerEntry(second));

      assertFalse(registry.renameKit(first, "SECOND"));
      assertFalse(registry.renameKit(first, "current"));

      assertSame(first, registry.findByName("first").orElseThrow());
      assertSame(second, registry.findByName("second").orElseThrow());
      assertEquals(2, registry.getRegistry().size());
   }

   @Test
   void unregisteringCurrentKitClearsSelection() {
      KitRegistry registry = new KitRegistry();
      Kit kit = new Kit("selected");
      assertTrue(registry.registerEntry(kit));
      registry.setCurrentKitName("SELECTED");

      assertTrue(registry.unregisterKit(kit));

      assertNull(KitRegistry.getCurrentKit(registry));
      assertTrue(registry.getRegistry().isEmpty());
   }

   @Test
   void staleEqualNamedKitCannotRemoveLiveInstance() {
      KitRegistry registry = new KitRegistry();
      Kit live = new Kit("same");
      Kit stale = new Kit("same");
      assertTrue(registry.registerEntry(live));
      registry.setCurrentKitName("same");

      assertFalse(registry.unregisterKit(stale));
      assertFalse(registry.unregisterEntry(stale));

      assertSame(live, registry.findByName("same").orElseThrow());
      assertSame(live, KitRegistry.getCurrentKit(registry));
      assertEquals(1, registry.getRegistry().size());
   }

   @Test
   void staleEqualNamedKitCannotReplaceOrRenameLiveInstance() {
      KitRegistry registry = new KitRegistry();
      Kit live = new Kit("same");
      Kit stale = new Kit("same");
      Kit replacement = new Kit("replacement");
      assertTrue(registry.registerEntry(live));

      assertFalse(registry.replaceKit(stale, replacement));
      assertFalse(registry.renameKit(stale, "renamed"));

      assertSame(live, registry.findByName("same").orElseThrow());
      assertTrue(registry.findByName("replacement").isEmpty());
      assertTrue(registry.findByName("renamed").isEmpty());
      assertEquals(1, registry.getRegistry().size());
   }

   @Test
   void malformedRootDoesNotDiscardExistingState() {
      KitRegistry registry = new KitRegistry();
      Kit keep = new Kit("keep");
      assertTrue(registry.registerEntry(keep));
      registry.setCurrentKitName("keep");

      assertThrows(IllegalArgumentException.class, () -> registry.fromJson(new JsonArray()));

      assertSame(keep, registry.findByName("keep").orElseThrow());
      assertSame(keep, KitRegistry.getCurrentKit(registry));
   }
   @Test
   void diskValidationRejectsUnresolvableItemsWithoutReplacingExistingKits() {
      KitRegistry registry = new KitRegistry();
      Kit existing = new Kit("keep");
      assertTrue(registry.registerEntry(existing));

      JsonObject malformed = new JsonObject();
      JsonArray items = new JsonArray();
      JsonObject item = new JsonObject();
      item.addProperty("id", "minecraft:missing_item");
      JsonObject slot = new JsonObject();
      slot.addProperty("slot", 0);
      slot.add("item", item);
      items.add(slot);
      malformed.add("broken", items);

      assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(malformed));
      assertSame(existing, registry.findByName("keep").orElseThrow());
      assertEquals(1, registry.getRegistry().size());
   }

}
