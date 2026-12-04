package dev.schizo.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.schizo.client.ClientContext;
import dev.schizo.client.managers.ConfigurationManager;
import dev.schizo.client.managers.ModuleRegistry;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.options.PresetCategory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Strict explicit imports, separate from the deliberately tolerant startup loader. */
public final class ConfigImportTransaction {
   private ConfigImportTransaction() {
   }

   private record Target(Module module, JsonElement desired) {
   }

   public static void applyModule(Module module, JsonElement desired) {
      exclusively(() -> applyBatch(List.of(new Target(module, desired))));
   }

   public static void applySelectedModules(List<Module> modules, JsonObject preset) {
      exclusively(() -> {
         ModuleConfigSchema.validate(preset);
         List<Target> targets = new ArrayList<>();
         for (Module module : modules) {
            JsonElement desired = LegacyBranding.findModuleConfig(preset, module.getConfigName());
            if (desired != null) targets.add(new Target(module, desired));
         }
         applyBatch(targets);
      });
   }

   public static void applyCategory(PresetCategory category, JsonElement desired) {
      exclusively(() -> {
         JsonObject object = desired.getAsJsonObject();
         if (category == PresetCategory.MACRO) {
            var registry = ClientContext.macroRegistry;
            registry.validateForLoad(object);
            JsonStateTransaction.apply(registry::toJson, registry::fromJson,
               protectRollback(registry::fromJson, "macros.json"), object);
         } else if (category == PresetCategory.HUD) {
            List<Target> targets = new ArrayList<>();
            for (Module module : ClientContext.moduleRegistry.getRegistry()) {
               if (!(module instanceof HudWidgetModule) && !(module instanceof HUDModule)) continue;
               JsonElement entry = object.get(module.getConfigName());
               if (entry == null) continue;
               JsonObject filtered = entry.getAsJsonObject().deepCopy();
               filtered.remove("key");
               filtered.remove("state");
               filtered.remove("mouse");
               targets.add(new Target(module, filtered));
            }
            applyBatch(targets);
         } else {
            ModuleRegistry registry = ClientContext.moduleRegistry;
            registry.validateForLoad(object);
            // Category filters are retained for application; rollback uses the full
            // registry snapshot rather than applying the category filter a second time.
            JsonStateTransaction.apply(registry::toJson,
               value -> {
                  category.fromJson(value);
                  requireCompleteRegistryLoad(registry);
               },
               protectRollback(value -> {
                  registry.fromJson(value);
                  requireCompleteRegistryLoad(registry);
               }, "modules.json"), object);
         }
      });
   }

   private static void exclusively(Runnable operation) {
      ConfigurationManager manager = ClientContext.configurationManager;
      if (manager == null) operation.run();
      else manager.applyConfigImport(operation);
   }

   private static void requireCompleteRegistryLoad(ModuleRegistry registry) {
      if (registry.getLastConfigLoadReport().totalIssueCount() != 0) {
         throw new IllegalArgumentException("Preset contains rejected module configuration values");
      }
   }

   private static void validateModule(Module module, JsonElement desired) {
      if (!(desired instanceof JsonObject object)) {
         throw new IllegalArgumentException("Imported module configuration must be an object");
      }
      if (!object.has("settings")) return;
      if (!(object.get("settings") instanceof JsonObject settings)) {
         throw new IllegalArgumentException("Imported module settings must be an object");
      }
      for (Setting<?> setting : module.getSettings()) {
         if (!setting.isExcludedFromConfig() && settings.has(setting.getConfigName())) {
            setting.validateForLoad(settings.get(setting.getConfigName()));
         }
      }
   }

   private static void applyChecked(Module module, JsonElement state) {
      module.fromJson(state);
      if (!module.getLastConfigLoadIssues().isEmpty()) {
         throw new IllegalArgumentException("Import contains rejected values for " + module.getName());
      }
   }

   private static void applyBatch(List<Target> targets) {
      if (targets.isEmpty()) return;
      JsonObject desired = new JsonObject();
      JsonObject snapshot = new JsonObject();
      boolean modules = false;
      boolean hud = false;
      for (int i = 0; i < targets.size(); i++) {
         Target target = targets.get(i);
         validateModule(target.module(), target.desired());
         desired.add(Integer.toString(i), target.desired());
         snapshot.add(Integer.toString(i), target.module().toJson().deepCopy());
         if (target.module() instanceof HudWidgetModule) hud = true;
         else modules = true;
      }
      List<String> configs = new ArrayList<>();
      if (modules) configs.add("modules.json");
      if (hud) configs.add("hud.json");
      JsonStateTransaction.apply(() -> snapshot,
         value -> {
            for (int i = 0; i < targets.size(); i++) {
               applyChecked(targets.get(i).module(), value.getAsJsonObject().get(Integer.toString(i)));
            }
         },
         protectRollback(value -> rollbackBatch(targets, value.getAsJsonObject()), configs.toArray(String[]::new)),
         desired);
   }

   private static void rollbackBatch(List<Target> targets, JsonObject snapshot) {
      Throwable first = null;
      for (int i = targets.size() - 1; i >= 0; i--) {
         try {
            applyChecked(targets.get(i).module(), snapshot.get(Integer.toString(i)));
         } catch (RuntimeException | Error failure) {
            if (first == null) first = failure;
            else if (first != failure) first.addSuppressed(failure);
         }
      }
      if (first instanceof RuntimeException failure) throw failure;
      if (first instanceof Error failure) throw failure;
   }

   private static Consumer<JsonElement> protectRollback(Consumer<JsonElement> rollback, String... configNames) {
      return state -> {
         try {
            rollback.accept(state);
         } catch (RuntimeException | Error failure) {
            ConfigurationManager manager = ClientContext.configurationManager;
            if (manager != null) {
               for (String configName : configNames) {
                  try {
                     manager.protectAfterFailedImport(configName);
                  } catch (RuntimeException | Error protectionFailure) {
                     if (failure != protectionFailure) failure.addSuppressed(protectionFailure);
                  }
               }
            }
            throw failure;
         }
      };
   }
}
