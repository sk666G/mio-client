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
import dev.schizo.client.integrations.MultiplayerCompatibilityPolicy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ConfigurableRegistry implements Iterable<JsonConfigurable> {
   private final List<JsonConfigurable> configurables = new ArrayList<>();
   private final Set<String> configIdentities = new HashSet<>();

   ConfigurableRegistry() {
      this.register(MultiplayerCompatibilityPolicy.GLOBAL);
      this.register(ClientContext.webhookManager);
      this.register(ClientContext.moduleRegistry);
      this.register(ClientContext.modulePreferencesRegistry);
      this.register(dev.schizo.client.config.FloatingPanelPreferences.GLOBAL);
      this.register(ClientContext.socialRegistry);
      this.register(ClientContext.waypointRegistry);
      this.register(ClientContext.macroRegistry);
      this.register(ClientContext.stashRegistry);
      this.register(ClientContext.hudModuleRegistry);
      this.register(ClientContext.kitRegistry);
      this.register(ClientContext.autoPresetRegistry);
      this.register(ClientContext.contextProfileRegistry);
      this.register(ClientContext.aliasRegistry);
      this.register(ClientContext.chatFilterRegistry);
      this.register(ClientContext.glintRegistry);
      this.register(ClientContext.commandRegistry);
      this.register(ClientContext.tradeRegistry);
      this.register(ClientContext.blockColorRegistry);
   }

   @Override
   public Iterator<JsonConfigurable> iterator() {
      return List.copyOf(this.configurables).iterator();
   }

   private void register(JsonConfigurable configurable) {
      if (configurable == null) {
         throw new IllegalArgumentException("Configurable must not be null");
      }
      String configName = configurable.getConfigName();
      registerConfigIdentity(this.configIdentities, configName);
      this.configurables.add(configurable);
   }

   static String normalizeConfigIdentity(String configName) {
      if (configName == null || configName.isBlank()) {
         throw new IllegalStateException("Configurable has no configuration file name");
      }
      String portableName = configName.replace('\\', '/');
      if (portableName.startsWith("/")
         || portableName.matches("^[A-Za-z]:/.*")
         || portableName.indexOf(':') >= 0) {
         throw new IllegalStateException("Configuration file name must be relative: " + configName);
      }
      Path relative;
      try {
         relative = Path.of(portableName);
      } catch (RuntimeException invalidPath) {
         throw new IllegalStateException("Invalid configuration file name: " + configName, invalidPath);
      }
      // Leading parent components survive Path.normalize(), so equality alone
      // cannot establish that a registration stays inside the configuration root.
      for (Path component : relative) {
         String segment = component.toString();
         if (segment.equals("..") || segment.equals(".")) {
            throw new IllegalStateException("Unsafe configuration file name: " + configName);
         }
      }
      if (relative.isAbsolute()
         || !relative.equals(relative.normalize())
         || relative.getNameCount() < 1
         || !relative.getFileName().toString().endsWith(".json")) {
         throw new IllegalStateException("Unsafe configuration file name: " + configName);
      }
      return relative.normalize().toString().replace('\\', '/').toLowerCase(Locale.ROOT);
   }

   static void registerConfigIdentity(Set<String> identities, String configName) {
      String identity = normalizeConfigIdentity(configName);
      if (!identities.add(identity)) {
         throw new IllegalStateException("Duplicate configuration file identity: " + configName);
      }
   }
}
