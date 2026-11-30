package dev.schizo.client.config;

/** Safe Mode suppresses runtime module enablement; do not serialize that temporary state over saved preferences. */
public final class SafeModePersistencePolicy {
   private SafeModePersistencePolicy() {}

   public static boolean shouldPreserve(boolean safeModeActive, String configName) {
      return safeModeActive && ("modules.json".equals(configName) || "hud.json".equals(configName));
   }
}
