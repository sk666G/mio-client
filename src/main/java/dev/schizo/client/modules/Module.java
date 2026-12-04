/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.config.ModuleConfigLoadReport;
import dev.schizo.client.config.SafeModeManager;
import dev.schizo.client.integrations.MultiplayerCompatibilityWarnings;
import dev.schizo.client.integrations.MultiplayerCompatibilityPolicy;
import dev.schizo.client.ClientContext;
import dev.schizo.client.NamedFeature;
import dev.schizo.client.events.bus.EventBus;
import dev.schizo.client.utils.Toggleable;
import dev.schizo.client.render.text.LanguageTable;
import dev.schizo.client.managers.AliasRegistry;
import dev.schizo.client.utils.inventory.RegistryContainer;
import dev.schizo.client.events.ModuleToggleEvent;
import dev.schizo.client.settings.JsonConfigurable;
import dev.schizo.client.settings.JsonBoolean;
import dev.schizo.client.settings.Setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.ChatFormatting;

public class Module extends NamedFeature implements Toggleable, ClientAccess, RegistryContainer, JsonConfigurable {
   private final String descriptionTranslationKey;
   private final ModuleCategory category;
   private final List<Setting<?>> settings;
   private final String[] aliases;
   private Keybind keybind;
   private volatile boolean enabled;
   private volatile long lifecycleGeneration;
   // Lifecycle hooks may call back into this module. Never overlap two transitions.
   private boolean enabling;
   private boolean disabling;
   private boolean disableRequested;
   private String pauseReason;
   private boolean drawn;
   private boolean workInProgress;
   private boolean ignoreEnabledState;
   private boolean compatibilityPolicySuppressed;
   private final List<ModuleConfigLoadReport.Issue> lastConfigLoadIssues = new ArrayList<>();

   public Module(String name, String description, ModuleCategory category, String... aliases) {
      super(name);
      this.descriptionTranslationKey = "descriptions.modules." + this.getName();
      this.settings = new ArrayList<>();
      this.keybind = Keybind.UNBOUND;
      this.drawn = true;
      this.category = category;
      this.setDescription(description);
      String[] suppliedAliases = Objects.requireNonNullElseGet(aliases, () -> new String[0]);
      this.aliases = Arrays.copyOf(suppliedAliases, suppliedAliases.length + 1);
      this.aliases[suppliedAliases.length] = name;
   }

   public Module(String name, ModuleCategory category, String... aliases) {
      this(name, "", category, aliases);
   }

   public <S extends Setting<?>> S add(S setting) {
      this.register(setting);
      return setting;
   }

   public <S extends Setting<?>> S add(S setting, Setting<?> precedingSetting) {
      int insertionIndex = this.settings.indexOf(precedingSetting) + 1;
      this.settings.add(insertionIndex, setting);
      return setting;
   }

   public boolean register(Setting<?> setting) {
      return this.settings.add(setting);
   }

   @Override
   public void enable() {
      if (this.enabling || this.disabling) return;
      this.enabling = true;
      try {
         this.enableInternal();
      } finally {
         this.enabling = false;
         this.disableRequested = false;
      }
   }

   private void enableInternal() {
      if (SafeModeManager.GLOBAL.isActive()) {
         return;
      }
      if (this.isToggled()) {
         return;
      }
      MultiplayerCompatibilityWarnings.warnIfNeeded(this);
      if (MultiplayerCompatibilityPolicy.GLOBAL.shouldBlock(this)) {
         this.compatibilityPolicySuppressed = true;
         return;
      }
      this.compatibilityPolicySuppressed = false;
      this.pauseReason = null;
      this.lifecycleGeneration++;
      this.enabled = true;
      EventBus eventBus = ClientAccess.eventBus;
      try {
         eventBus.subscribe(this);
      } catch (RuntimeException | Error subscriptionFailure) {
         this.lifecycleGeneration++;
         this.enabled = false;
         // A partially installed listener may have acquired owned work before
         // registration failed. Invalidate the activation and release that work
         // even when subscription rollback itself fails.
         Throwable failure = this.releaseOwnedWork(subscriptionFailure);
         failure = attemptCleanup(failure, () -> eventBus.unsubscribe(this));
         this.releaseOwnedWork(failure);
         throw subscriptionFailure;
      }

      Throwable lifecycleFailure = null;
      try {
         eventBus.post(new ModuleToggleEvent(this));
      } catch (RuntimeException | Error notificationFailure) {
         lifecycleFailure = notificationFailure;
      }
      if (lifecycleFailure == null && this.disableRequested) {
         this.finishDisable();
         return;
      }
      boolean toggleHookStarted = false;
      try {
         toggleHookStarted = true;
         this.onToggle();
      } catch (RuntimeException | Error toggleFailure) {
         if (lifecycleFailure != null && lifecycleFailure != toggleFailure) {
            lifecycleFailure.addSuppressed(toggleFailure);
         } else if (lifecycleFailure == null) {
            lifecycleFailure = toggleFailure;
         }
      }

      boolean enableHookStarted = false;
      if (lifecycleFailure == null && !this.disableRequested) {
         try {
            enableHookStarted = true;
            this.onEnable();
         } catch (RuntimeException | Error enableFailure) {
            lifecycleFailure = enableFailure;
         }
      }

      if (lifecycleFailure != null) {
         this.lifecycleGeneration++;
         this.enabled = false;
         this.compatibilityPolicySuppressed = false;
         lifecycleFailure = this.releaseOwnedWork(lifecycleFailure);
         lifecycleFailure = attemptCleanup(lifecycleFailure, () -> eventBus.unsubscribe(this));

         try {
            eventBus.postCleanup(new ModuleToggleEvent(this));
         } catch (RuntimeException | Error rollbackNotificationFailure) {
            if (rollbackNotificationFailure != lifecycleFailure) {
               lifecycleFailure.addSuppressed(rollbackNotificationFailure);
            }
         }

         if (toggleHookStarted) {
            try {
               this.onToggle();
            } catch (RuntimeException | Error rollbackToggleFailure) {
               if (rollbackToggleFailure != lifecycleFailure) {
                  lifecycleFailure.addSuppressed(rollbackToggleFailure);
               }
            }
         }

         if (enableHookStarted || this.disableRequested) {
            try {
               this.onDisable();
            } catch (RuntimeException | Error cleanupFailure) {
               if (cleanupFailure != lifecycleFailure) {
                  lifecycleFailure.addSuppressed(cleanupFailure);
               }
            }
         }

         // Rollback callbacks can themselves enqueue work. A failed activation owns
         // no surviving deferred work or pending input, even if cleanup failed.
         lifecycleFailure = this.releaseOwnedWork(lifecycleFailure);
         ClientAccess.logger.error("Module {} failed while enabling and was rolled back", this.getName(), lifecycleFailure);
         if (lifecycleFailure instanceof RuntimeException runtimeFailure) {
            throw runtimeFailure;
         }
         throw (Error)lifecycleFailure;
      }
      if (this.disableRequested) this.finishDisable();
   }

   public boolean unregister(Setting<?> setting) {
      return this.settings.remove(setting);
   }

   public String[] getAliases() {
      return this.aliases;
   }

   public String getInfo() {
      return null;
   }

   @Override
   public void setToggled(boolean toggled) {
      if (!toggled && !this.enabled) {
         this.compatibilityPolicySuppressed = false;
         return;
      }
      Toggleable.super.setToggled(toggled);
   }

   @Override
   public boolean isToggled() {
      return this.enabled;
   }

   /** Identifies the current activation; deferred work must not cross this boundary. */
   public final long getLifecycleGeneration() {
      return this.lifecycleGeneration;
   }

   /** Describes the most recently evaluated pause condition without running module logic from the GUI. */
   public String getRuntimeStatus() {
      if (!this.isToggled()) return "Disabled";
      return this.pauseReason == null ? "Enabled" : "Paused - " + this.pauseReason;
   }

   protected final boolean pauseWithReason(String reason) {
      this.pauseReason = reason;
      return true;
   }

   protected final boolean hasPauseReason() { return this.pauseReason != null; }

   protected final void clearPauseReason() {
      this.pauseReason = null;
   }

   public void onEnable() {
   }

   public void onToggle() {
   }

   public boolean isWip() {
      return this.workInProgress;
   }

   public boolean isDrawn() {
      return this.drawn;
   }

   public void setKeybind(Keybind keybind) {
      this.keybind = keybind;
   }

   protected void setWip(boolean workInProgress) {
      this.workInProgress = workInProgress;
   }

   public Keybind getKeybind() {
      return this.keybind;
   }

   public void onDisable() {
   }

   public void setDrawn(boolean drawn) {
      this.drawn = drawn;
   }

   @Override
   public String getDescription() {
      LanguageTable languageTable = ClientContext.languageTable;
      String translationKey = this.descriptionTranslationKey;
      String defaultDescription = super.getDescription();
      return languageTable.getTranslationOrDefault(translationKey, defaultDescription);
   }

   public List<ModuleConfigLoadReport.Issue> getLastConfigLoadIssues() {
      return List.copyOf(this.lastConfigLoadIssues);
   }

   @Override
   public void fromJson(JsonElement json) {
      this.lastConfigLoadIssues.clear();
      json = dev.schizo.client.config.LegacyBranding.migrateModule(getName(), json);
      if (!(json instanceof JsonObject moduleJson)) {
         return;
      }
      if (moduleJson.has("settings")) {
         JsonElement settingsElement = moduleJson.get("settings");
         if (settingsElement instanceof JsonObject settingsJson) {
            Iterator<Setting<?>> settingsIterator = this.getSettings().iterator();
            while (settingsIterator.hasNext()) {
               Setting<?> setting = settingsIterator.next();
               if (setting.isExcludedFromConfig() || !settingsJson.has(setting.getConfigName())) {
                  continue;
               }
               try {
                  setting.fromJson(settingsJson.get(setting.getConfigName()));
               } catch (Exception invalidSetting) {
                  this.lastConfigLoadIssues.add(new ModuleConfigLoadReport.Issue(
                     this.getName(),
                     setting.getConfigName(),
                     invalidSetting.getClass().getSimpleName()
                  ));
               }
            }
         } else {
            this.recordConfigIssue("settings", new IllegalArgumentException("Module settings must be a JSON object"));
         }
      }
      if (moduleJson.has("drawn")) {
         try {
            this.setDrawn(JsonBoolean.read(moduleJson.get("drawn")));
         } catch (RuntimeException invalidDrawn) {
            this.recordConfigIssue("drawn", invalidDrawn);
         }
      }
      if (moduleJson.has("key")) {
         try {
            Function<Keybind, Keybind> keybindModifier = keybind -> {
               int keyCode = moduleJson.get("key").getAsInt();
               Keybind codedKeybind = keybind.withCode(keyCode);
               Keybind.Mode mode = moduleJson.has("state")
                  ? Keybind.Mode.fromSerializedName(moduleJson.get("state").getAsString())
                  : Keybind.Mode.TOGGLE;
               return codedKeybind.withMode(mode);
            };
            this.modifyKeybind(keybindModifier);
         } catch (RuntimeException invalidKeybind) {
            this.recordConfigIssue("key", invalidKeybind);
         }
      }
      if (moduleJson.has("mouse")) {
         try {
            Function<Keybind, Keybind> mouseModifier =
               keybind -> keybind.withMouse(JsonBoolean.read(moduleJson.get("mouse")));
            this.modifyKeybind(mouseModifier);
         } catch (RuntimeException invalidMouseBinding) {
            this.recordConfigIssue("mouse", invalidMouseBinding);
         }
      }
      if (moduleJson.has("enabled") && !this.ignoreEnabledState) {
         try {
            this.setToggled(JsonBoolean.read(moduleJson.get("enabled")));
         } catch (RuntimeException invalidEnabledState) {
            this.recordConfigIssue("enabled", invalidEnabledState);
         }
      }
   }

   private void recordConfigIssue(String fieldName, Throwable failure) {
      this.lastConfigLoadIssues.add(new ModuleConfigLoadReport.Issue(
         this.getName(),
         fieldName,
         failure == null ? "UnknownFailure" : failure.getClass().getSimpleName()
      ));
   }

   @Override
   public JsonElement toJson() {
      JsonObject moduleJson = new JsonObject();
      if (!this.ignoreEnabledState) {
         moduleJson.addProperty("enabled", this.enabled || this.compatibilityPolicySuppressed);
      }
      moduleJson.addProperty("key", this.keybind.code());
      moduleJson.addProperty("state", this.keybind.mode().getSerializedName());
      moduleJson.addProperty("mouse", this.keybind.mouse());
      moduleJson.addProperty("drawn", this.drawn);
      JsonObject settingsJson = new JsonObject();
      Iterator<Setting<?>> settingsIterator = this.getSettings().iterator();
      while (settingsIterator.hasNext()) {
         Setting<?> setting = settingsIterator.next();
         if (!setting.isGroupOnly() && !setting.isExcludedFromConfig()) {
            String configName = setting.getConfigName();
            JsonElement settingJson = setting.toJson();
            settingsJson.add(configName, settingJson);
         }
      }
      moduleJson.add("settings", settingsJson);
      return moduleJson;
   }

   public ModuleCategory getCategory() {
      return this.category;
   }

   @Override
   public void disable() {
      this.compatibilityPolicySuppressed = false;
      this.disableInternal();
   }

   /** Disables a running module for policy reasons without overwriting its saved enable preference. */
   public void suspendForCompatibilityPolicy() {
      if (!this.enabled) {
         return;
      }
      this.compatibilityPolicySuppressed = true;
      this.disableInternal();
   }

   /** Explicitly clears a policy-suspended module's saved enabled preference. */
   public void resetCompatibilityPolicyPreference() {
      if (this.enabled) {
         this.disable();
      } else {
         this.compatibilityPolicySuppressed = false;
      }
   }

   private void disableInternal() {
      if (this.disabling || !this.isToggled()) return;
      if (this.enabling) {
         // Complete the current activation callback before cleanup: otherwise the
         // callback can acquire resources after onDisable has already released them.
         this.disableRequested = true;
         return;
      }
      this.finishDisable();
   }

   private void finishDisable() {
      this.disabling = true;
      this.lifecycleGeneration++;
      this.enabled = false;
      try {
         EventBus eventBus = ClientAccess.eventBus;
         Throwable lifecycleFailure = this.releaseOwnedWork(null);
         lifecycleFailure = attemptCleanup(lifecycleFailure, () -> eventBus.unsubscribe(this));
         lifecycleFailure = attemptCleanup(lifecycleFailure, () -> eventBus.postCleanup(new ModuleToggleEvent(this)));
         lifecycleFailure = attemptCleanup(lifecycleFailure, this::onToggle);
         lifecycleFailure = attemptCleanup(lifecycleFailure, this::onDisable);
         if (lifecycleFailure != null) {
            ClientAccess.logger.error("Module {} failed while disabling", this.getName(), lifecycleFailure);
            if (lifecycleFailure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
            throw (Error)lifecycleFailure;
         }
      } finally {
         this.disabling = false;
      }
   }

   private Throwable releaseOwnedWork(Throwable failure) {
      failure = attemptCleanup(failure, () -> {
         if (ClientContext.taskScheduler != null) ClientContext.taskScheduler.cancelOwnedTasks(this);
      });
      return attemptCleanup(failure, this::clearOwnedInputOverrides);
   }

   private static Throwable attemptCleanup(Throwable primary, Runnable cleanup) {
      try {
         cleanup.run();
      } catch (RuntimeException | Error failure) {
         if (primary == null) return failure;
         if (primary != failure) primary.addSuppressed(failure);
      }
      return primary;
   }

   private void clearOwnedInputOverrides() {
      if (ClientContext.inputOverrides != null) {
         ClientContext.inputOverrides.clearRequests(this);
      }
   }

   public String getInfoString() {
      AliasRegistry aliasRegistry = ClientContext.aliasRegistry;
      String moduleAlias = AliasRegistry.getModuleAlias(aliasRegistry, this);
      String info = this.getInfo();
      String infoSuffix;
      if (info != null) {
         String openingColor = String.valueOf(ChatFormatting.GRAY);
         String infoColor = String.valueOf(ChatFormatting.WHITE);
         String closingColor = String.valueOf(ChatFormatting.GRAY);
         infoSuffix = openingColor + " [" + infoColor + info + closingColor + "]";
      } else {
         infoSuffix = "";
      }
      return moduleAlias + infoSuffix;
   }

   public void modifyKeybind(Function modifier) {
      this.keybind = (Keybind)modifier.apply(this.keybind);
   }

   @Override
   public String getConfigName() {
      return this.getName();
   }

   protected void ignoreState() {
      this.ignoreEnabledState = true;
   }

   public List<Setting<?>> getSettings() {
      return this.settings;
   }

   @Override
   public boolean unregister(Object entry) {
      return this.unregister((Setting<?>)entry);
   }

   @Override
   public boolean register(Object entry) {
      return this.register((Setting<?>)entry);
   }

   @Override
   public Collection getRegistry() {
      return this.getSettings();
   }

}
