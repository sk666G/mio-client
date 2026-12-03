package dev.schizo.client.bootstrap;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class MixinModuleBindingSourceTest {
   private static final Pattern STATIC_REGISTRY_LOOKUP = Pattern.compile(
      "(?m)^\\s*private\\s+static\\s+.*=\\s*MixinModuleRegistry\\.getModule\\("
   );

   @Test
   void mixinsDoNotResolveModulesBeforeRegistryBinding() throws IOException {
      Path mixinRoot = Path.of("src", "main", "java", "dev", "schizo", "mixin");

      List<String> offenders;
      try (Stream<Path> sources = Files.walk(mixinRoot)) {
         offenders = sources
            .filter(path -> path.toString().endsWith(".java"))
            .filter(MixinModuleBindingSourceTest::containsUnsafeModuleLookup)
            .map(mixinRoot::relativize)
            .map(Path::toString)
            .sorted()
            .toList();
      }

      assertTrue(
         offenders.isEmpty(),
         "Mixin sources must not resolve modules from static initialization or bypass MixinModuleRegistry: " + offenders
      );
   }

   @Test
   void requiredBindingsArePreflightedOnceBeforePublication() throws IOException {
      String source = Files.readString(Path.of("src", "main", "java", "dev", "schizo",
         "client", "bootstrap", "MixinModuleRegistry.java"));
      int bindStart = source.indexOf("public static synchronized void bind(");
      assertTrue(bindStart >= 0, "Binding must serialize competing initialization attempts");
      String bind = source.substring(bindStart);
      var fields = Pattern.compile("public static volatile (\\w+) (\\w+);").matcher(source);
      var resolvedTypes = new java.util.HashSet<String>();
      var resolution = Pattern.compile("(\\w+) resolved(\\w+) = requireModule\\(registry, (\\w+)\\.class\\);").matcher(bind);
      int lastResolution = -1;
      while (resolution.find()) {
         assertTrue(resolution.group(1).equals(resolution.group(2)));
         assertTrue(resolution.group(2).equals(resolution.group(3)));
         assertTrue(resolvedTypes.add(resolution.group(1)), "Duplicate lookup: " + resolution.group(1));
         lastResolution = resolution.end();
      }
      assertTrue(lastResolution >= 0);
      var fieldTypes = new java.util.HashSet<String>();
      int fieldCount = 0;
      int registryPublication = bind.indexOf("moduleRegistry = registry;");
      while (fields.find()) {
         fieldCount++;
         String type = fields.group(1);
         fieldTypes.add(type);
         int publication = bind.indexOf(fields.group(2) + " = resolved" + type + ";");
         assertTrue(publication > lastResolution, "Field published before validation: " + fields.group(2));
         assertTrue(registryPublication > publication, "Registry published before " + fields.group(2));
      }
      assertTrue(fieldCount > 0);
      assertTrue(fieldTypes.equals(resolvedTypes), "Every required type must be resolved");
      assertTrue(bind.indexOf("if (existingRegistry == registry) return;") < lastResolution);
   }

   private static boolean containsUnsafeModuleLookup(Path source) {
      try {
         String text = Files.readString(source);
         return text.contains("ClientContext.getModule(")
            || STATIC_REGISTRY_LOOKUP.matcher(text).find();
      } catch (IOException readFailure) {
         throw new IllegalStateException("Could not inspect mixin source " + source, readFailure);
      }
   }
}
