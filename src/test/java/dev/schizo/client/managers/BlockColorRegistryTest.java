package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.awt.Color;
import org.junit.jupiter.api.Test;

class BlockColorRegistryTest {
   @org.junit.jupiter.api.BeforeAll
   static void bootstrapMinecraftRegistries() {
      net.minecraft.SharedConstants.tryDetectVersion();
      net.minecraft.server.Bootstrap.bootStrap();
   }

   @Test
   void unavailableBlockColorSurvivesRoundTripAndReplacement() {
      BlockColorRegistry registry = new BlockColorRegistry();
      JsonObject input = com.google.gson.JsonParser.parseString(
         "{\"blocks\":{\"optional_pack:missing_block\":[1,2,3,4],\"minecraft:stone\":[5,6,7,8]}}").getAsJsonObject();
      registry.validateForLoad(input);
      registry.fromJson(input);
      assertEquals(new Color(5, 6, 7, 8), registry.getColor(net.minecraft.world.level.block.Blocks.STONE));
      assertEquals(input.getAsJsonObject("blocks").get("optional_pack:missing_block"),
         registry.toJson().getAsJsonObject().getAsJsonObject("blocks").get("optional_pack:missing_block"));
      registry.putColor(net.minecraft.world.level.block.Blocks.STONE, Color.RED);
      assertTrue(registry.toJson().getAsJsonObject().getAsJsonObject("blocks").has("optional_pack:missing_block"));
      JsonObject empty = new JsonObject();
      empty.add("blocks", new JsonObject());
      registry.fromJson(empty);
      assertTrue(registry.toJson().getAsJsonObject().getAsJsonObject("blocks").isEmpty());
   }
   @Test
   void reloadReplacesPreviouslyLoadedColors() {
      BlockColorRegistry registry = new BlockColorRegistry();
      registry.putColor(null, Color.RED);

      JsonObject root = new JsonObject();
      root.add("blocks", new JsonObject());

      registry.fromJson(root);

      assertTrue(registry.getColors().isEmpty());
   }

   @Test
   void malformedRootDoesNotDiscardExistingState() {
      BlockColorRegistry registry = new BlockColorRegistry();
      registry.putColor(null, Color.RED);

      assertThrows(IllegalArgumentException.class, () -> registry.fromJson(new JsonObject()));

      assertEquals(Color.RED, registry.getColor(null));
      assertEquals(1, registry.getColors().size());
   }
   @Test
   void diskValidationRejectsMalformedColorsWithoutReplacingExistingState() {
      BlockColorRegistry registry = new BlockColorRegistry();
      registry.putColor(null, Color.RED);

      JsonObject malformed = new JsonObject();
      JsonObject blocks = new JsonObject();
      com.google.gson.JsonArray invalidColor = new com.google.gson.JsonArray();
      invalidColor.add(1);
      invalidColor.add(2);
      blocks.add("minecraft:stone", invalidColor);
      malformed.add("blocks", blocks);

      assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(malformed));
      assertEquals(Color.RED, registry.getColor(null));
      assertEquals(1, registry.getColors().size());
   }

}
