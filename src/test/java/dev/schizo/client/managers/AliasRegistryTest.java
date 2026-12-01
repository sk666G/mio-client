package dev.schizo.client.managers;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class AliasRegistryTest {
   @Test
   void reloadReplacesRemovedPlayerAliases() {
      AliasRegistry registry = new AliasRegistry();
      registry.setPlayerAlias("OldPlayer", "Old Alias");

      JsonObject root = new JsonObject();
      JsonObject players = new JsonObject();
      players.addProperty("NewPlayer", "New Alias");
      root.add("players", players);

      registry.fromJson(root);

      assertEquals("OldPlayer", registry.getPlayerAlias("OldPlayer"));
      assertEquals("New Alias", registry.getPlayerAlias("NewPlayer"));
   }

   @Test
   void malformedRootDoesNotDiscardExistingAliases() {
      AliasRegistry registry = new AliasRegistry();
      registry.setPlayerAlias("Player", "Alias");

      assertThrows(IllegalArgumentException.class, () -> registry.fromJson(new JsonArray()));

      assertEquals("Alias", registry.getPlayerAlias("Player"));
   }

   @Test
   void playerAliasesUseCaseInsensitiveIdentity() {
      AliasRegistry registry = new AliasRegistry();
      registry.setPlayerAlias("Alice", "First");

      assertEquals("First", registry.getPlayerAlias("alice"));

      registry.setPlayerAlias("ALICE", "Second");
      assertEquals("Second", registry.getPlayerAlias("Alice"));

      registry.removePlayerAlias("aLiCe");
      assertEquals("Alice", registry.getPlayerAlias("Alice"));
   }

   @Test
   void reloadCollapsesCaseOnlyDuplicatePlayerNames() {
      AliasRegistry registry = new AliasRegistry();

      JsonObject root = new JsonObject();
      JsonObject players = new JsonObject();
      players.addProperty("Alice", "First");
      players.addProperty("ALICE", "Second");
      root.add("players", players);

      registry.fromJson(root);

      assertEquals("Second", registry.getPlayerAlias("alice"));
      JsonObject savedPlayers = registry.toJson().getAsJsonObject().getAsJsonObject("players");
      assertEquals(1, savedPlayers.size());
   }

   @Test
   void diskValidationRejectsMalformedNestedAliasesWithoutReplacingExistingState() {
      AliasRegistry registry = new AliasRegistry();
      registry.setPlayerAlias("Player", "Keep");

      JsonObject malformed = new JsonObject();
      JsonObject players = new JsonObject();
      players.add("Player", new JsonObject());
      malformed.add("players", players);

      assertThrows(IllegalArgumentException.class, () -> registry.validateForLoad(malformed));
      assertEquals("Keep", registry.getPlayerAlias("Player"));
   }

   @Test
   void rejectedNullAliasesPreserveExistingStateAndRemainReadable() {
      AliasRegistry registry = new AliasRegistry();
      registry.setPlayerAlias("Player", "Keep");

      assertThrows(NullPointerException.class, () -> registry.setPlayerAlias("PLAYER", null));
      assertThrows(NullPointerException.class, () -> registry.setModuleAlias(null, "Alias"));
      assertEquals("Keep", registry.getPlayerAlias("player"));

      var saved = registry.toJson();
      registry.validateForLoad(saved);
      AliasRegistry restored = new AliasRegistry();
      restored.fromJson(saved);
      assertEquals("Keep", restored.getPlayerAlias("Player"));
   }

   @Test
   void nullModuleAliasStillRemovesAnExistingAlias() {
      AliasRegistry registry = new AliasRegistry();
      var module = new dev.schizo.client.modules.Module("Example", dev.schizo.client.modules.ModuleCategory.MISC);
      registry.setModuleAlias(module, "Renamed");
      registry.setModuleAlias(module, null);
      assertEquals("Example", AliasRegistry.getModuleAlias(registry, module));
      registry.validateForLoad(registry.toJson());
   }

}
