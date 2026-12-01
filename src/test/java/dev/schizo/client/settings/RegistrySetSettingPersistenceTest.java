package dev.schizo.client.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RegistrySetSettingPersistenceTest {
   @BeforeAll
   static void bootstrap() {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }

   @Test
   void retainsUnavailableIdentifiersWhileApplyingAvailableEntries() {
      var setting = new RegistrySetSetting<>("Items", BuiltInRegistries.ITEM);
      JsonArray input = new JsonArray();
      input.add("minecraft:stone");
      input.add("optional_pack:missing_item");
      setting.validateForLoad(input);
      setting.fromJson(input);

      assertTrue(setting.getValue().contains(Items.STONE));
      assertEquals(1, setting.getValue().size());
      assertTrue(setting.toJson().getAsJsonArray().toString().contains("optional_pack:missing_item"));

      setting.addEntry(Items.DIRT);
      var restored = new RegistrySetSetting<>("Items", BuiltInRegistries.ITEM);
      restored.fromJson(setting.toJson());
      assertTrue(restored.getValue().containsAll(Set.of(Items.STONE, Items.DIRT)));
      assertTrue(restored.toJson().getAsJsonArray().toString().contains("optional_pack:missing_item"));

      restored.modifyEntries(Set::clear);
      assertTrue(restored.toJson().getAsJsonArray().isEmpty());
   }

   @Test
   void resetAndReplacementDiscardPreviousUnavailableEntries() {
      var setting = new RegistrySetSetting<>("Items", BuiltInRegistries.ITEM, Items.STONE);
      JsonArray unavailable = new JsonArray();
      unavailable.add("optional_pack:missing_item");
      setting.fromJson(unavailable);
      setting.modifyEntries(ignored -> {});
      assertTrue(setting.toJson().toString().contains("optional_pack:missing_item"));
      setting.reset();
      assertTrue(setting.getValue().contains(Items.STONE));
      assertFalse(setting.toJson().toString().contains("optional_pack:missing_item"));

      setting.fromJson(unavailable);
      setting.fromJson(new JsonArray());
      assertTrue(setting.toJson().getAsJsonArray().isEmpty());
   }

   @Test
   void nonDefaultNamespaceRoundTripsAsAnIdentifier() {
      var registry = new net.minecraft.core.MappedRegistry<Object>(
         net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.Identifier.parse("test:entries")),
         com.mojang.serialization.Lifecycle.stable());
      Object entry = new Object();
      net.minecraft.core.Registry.register(registry, net.minecraft.resources.Identifier.parse("example_pack:widget"), entry);
      registry.freeze();
      var setting = new RegistrySetSetting<>("Entries", registry);
      setting.addEntry(entry);
      var saved = setting.toJson().getAsJsonArray();
      assertEquals("example_pack:widget", saved.get(0).getAsString());
      var restored = new RegistrySetSetting<>("Entries", registry);
      restored.validateForLoad(saved);
      restored.fromJson(saved);
      assertEquals(Set.of(entry), restored.getValue());
   }
}
