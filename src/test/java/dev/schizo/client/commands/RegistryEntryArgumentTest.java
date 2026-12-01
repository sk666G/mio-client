package dev.schizo.client.commands;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RegistryEntryArgumentTest {
   @BeforeAll
   static void bootstrap() {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }

   @Test
   void namespacedSuggestionsAreAcceptedByBothRegistryArguments() throws Exception {
      var registry = new MappedRegistry<Object>(ResourceKey.createRegistryKey(Identifier.parse("test:entries")), Lifecycle.stable());
      Object entry = new Object();
      Registry.register(registry, Identifier.parse("example_pack:widget"), entry);
      registry.freeze();
      var direct = new RegistryEntryArgument(registry, (context, value) -> true);
      var grouped = new RegistryEntryArgument.GroupedEntries(registry, (context, value) -> true, Object[]::new);

      for (var argument : new com.mojang.brigadier.arguments.ArgumentType[]{direct, grouped}) {
         var suggestions = (com.mojang.brigadier.suggestion.Suggestions)
            argument.listSuggestions(null, new SuggestionsBuilder("", 0)).get();
         assertTrue(suggestions.getList().stream().anyMatch(suggestion -> suggestion.getText().equals("example_pack:widget")));
      }
      StringReader reader = new StringReader("example_pack:widget rest");
      assertSame(entry, direct.parse(reader));
      assertEquals(' ', reader.peek());
      assertSame(entry, direct.parse(new StringReader("\"example_pack:widget\"")));
      assertArrayEquals(new Object[]{entry}, grouped.parse(new StringReader("example_pack:widget")));
   }

   @Test
   void groupedAliasesRemainCaseInsensitive() throws Exception {
      var grouped = new RegistryEntryArgument.GroupedEntries(
         net.minecraft.core.registries.BuiltInRegistries.BLOCK, (context, value) -> true,
         net.minecraft.world.level.block.Block[]::new);
      Object[] entries = grouped.parse(new StringReader("BEDS"));
      assertTrue(java.util.Arrays.asList(entries).contains(net.minecraft.world.level.block.Blocks.RED_BED));
   }
}
