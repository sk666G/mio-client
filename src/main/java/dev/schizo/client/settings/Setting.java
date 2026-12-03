/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.settings;

import dev.schizo.client.ClientContext;
import dev.schizo.client.NamedFeature;
import dev.schizo.client.settings.ValueProvider;
import dev.schizo.client.config.EnumJsonConverter;
import dev.schizo.client.settings.SettingLabelCondition;

import java.util.Objects;
import java.util.function.Predicate;

public abstract class Setting<T> extends NamedFeature implements ValueProvider<T>, JsonConfigurable {
   private T defaultValue;
   public boolean expanded;
   public boolean visibilityDependency;
   public boolean opaqueColor;
   public boolean groupOnly;
   private Predicate<? super T> visibilityPredicate;
   private String configName;
   private String boundaryLabel;
   protected Runnable changeCallback;
   private boolean dispatchingChangeCallback;
   // Packet-event handlers read committed settings from network threads.
   private volatile T value;
   private T stagedValue;
   private T minimumValue;
   private T maximumValue;
   private T previousValue;
   private boolean numericBoundsEnabled;
   private boolean excludedFromConfig;
   private SettingLabelCondition boundaryLabelCondition;

   public boolean isAtMaximum() {
      Object maximum = this.getMaximumValue();
      return maximum.equals(this.getValue());
   }

   public Setting<T> markVisibilityDependency() {
      this.visibilityDependency = true;
      return this;
   }

   public String getBoundaryLabel() {
      return this.boundaryLabel;
   }

   public Setting(String name, T defaultValue, T minimumValue, T maximumValue, Predicate<? super T> visibilityPredicate) {
      super(name);
      this.configName = this.getName();
      this.boundaryLabel = "";
      this.defaultValue = defaultValue;
      this.minimumValue = minimumValue;
      this.maximumValue = maximumValue;
      this.visibilityPredicate = visibilityPredicate;
      this.value = defaultValue;
      this.stagedValue = defaultValue;
      this.previousValue = defaultValue;
      this.numericBoundsEnabled = true;
   }

   public Setting(String name, T defaultValue, Predicate<? super T> visibilityPredicate) {
      super(name);
      this.configName = this.getName();
      this.boundaryLabel = "";
      this.defaultValue = defaultValue;
      this.visibilityPredicate = visibilityPredicate;
      this.value = defaultValue;
      this.stagedValue = defaultValue;
      this.previousValue = defaultValue;
   }

   public Setting(String name, T defaultValue) {
      super(name);
      this.configName = this.getName();
      this.boundaryLabel = "";
      this.defaultValue = defaultValue;
      this.value = defaultValue;
      this.stagedValue = defaultValue;
      this.previousValue = defaultValue;
   }

   public Setting(String name, T defaultValue, T minimumValue, T maximumValue) {
      super(name);
      this.configName = this.getName();
      this.boundaryLabel = "";
      this.defaultValue = defaultValue;
      this.minimumValue = minimumValue;
      this.maximumValue = maximumValue;
      this.value = defaultValue;
      this.stagedValue = defaultValue;
      this.previousValue = defaultValue;
      this.numericBoundsEnabled = true;
   }

   public void reset() {
      this.setValue(this.defaultValue);
   }

   @Override
   public boolean equals(Object other) {
      if (this == other) {
         return true;
      }

      if (other == null || this.getClass() != other.getClass()) {
         return false;
      }

      if (!super.equals(other)) {
         return false;
      }

      Setting<?> otherSetting = (Setting<?>)other;
      return Objects.equals(
         this.configName,
         otherSetting.configName
      );
   }

   @Override
   public int hashCode() {
      return Objects.hash(super.hashCode(), this.configName);
   }

   @Override
   public T getValue() {
      return this.value;
   }

   public String getValueTypeName(Object candidate) {
      return candidate.getClass().getSimpleName();
   }

   public boolean hasStringValue() {
      return this.value instanceof String;
   }

   public T getPreviousValue() {
      return this.previousValue;
   }

   public T getStagedValue() {
      return this.stagedValue;
   }

   public boolean shouldDisplayBoundaryLabel() {
      if (this.hasNumericValue() && !this.boundaryLabel.isEmpty()) {
         return this.boundaryLabelCondition.matches(this);
      }
      return false;
   }

   @Override
   public String getConfigName() {
      return this.configName;
   }

   public T getMaximumValue() {
      return this.maximumValue;
   }

   public boolean isAtMinimum() {
      Object minimum = this.getMinimumValue();
      return minimum.equals(this.getValue());
   }

   public T getDefaultValue() {
      return this.defaultValue;
   }

   @SafeVarargs
   public final Setting<T> dependsOn(Setting<?>... dependencies) {
      Predicate<T> dependencyVisibility = ignoredValue -> {
         for (Setting<?> dependency : dependencies) {
            if (dependency.groupOnly || dependency.visibilityDependency) {
               if (!dependency.isExpanded()) {
                  return false;
               }

               if (!dependency.isVisible()) {
                  return false;
               }
            } else {
               Boolean dependencyValue = (Boolean)dependency.getValue();
               if (!dependencyValue) {
                  return false;
               }
            }
         }
         return true;
      };
      this.addVisibilityPredicate(dependencyVisibility);
      return this;
   }

   public final Setting<T> setBoundaryLabel(String label, SettingLabelCondition condition) {
      this.boundaryLabel = label;
      this.boundaryLabelCondition = condition;
      return this;
   }

   public void hideWithoutBaritone() {
      Predicate<T> baritoneAvailable = ignoredValue -> ClientContext.baritoneBridge.isAvailable();
      this.addVisibilityPredicate(baritoneAvailable);
   }

   public void setExcludedFromConfig(boolean excluded) {
      this.excludedFromConfig = excluded;
   }

   public Setting<T> forceOpaqueColor() {
      this.opaqueColor = true;
      return this;
   }

   public final boolean hasChangeCallback() {
      return this.changeCallback != null;
   }

   public void runChangeCallback() {
      if (this.changeCallback == null) {
         return;
      }
      if (this.dispatchingChangeCallback) {
         throw new IllegalStateException("Recursive setting callback: " + this.getConfigName());
      }
      this.dispatchingChangeCallback = true;
      try {
         this.changeCallback.run();
      } catch (RuntimeException | Error callbackFailure) {
         dev.schizo.client.ClientAccess.logger.error("Setting change callback failed for {}", this.getConfigName(), callbackFailure);
         throw callbackFailure;
      } finally {
         this.dispatchingChangeCallback = false;
      }
   }

   public boolean isGroupOnly() {
      return this.groupOnly;
   }

   public boolean isExpanded() {
      return this.expanded
         && this.visibilityDependency;
   }

   public boolean isVisible() {
      if (this.visibilityPredicate == null) {
         return true;
      }

      Predicate<? super T> predicate = this.visibilityPredicate;
      return predicate.test(this.getValue());
   }

   public void setConfigName(String configName) {
      this.configName = configName;
   }

   public boolean isNumericBoundsEnabled() {
      return this.numericBoundsEnabled;
   }

   public void disableNumericBounds() {
      this.numericBoundsEnabled = false;
   }

   public boolean isExcludedFromConfig() {
      return this.excludedFromConfig;
   }

   public boolean hasNumericValue() {
      return this.value instanceof Number;
   }

   public void setChangeCallback(Runnable callback) {
      this.changeCallback = callback;
   }

   public void setStagedValue(T stagedValue) {
      this.stagedValue = stagedValue;
   }

   public String getStagedEnumDisplayName() {
      Enum stagedChoice = (Enum)this.stagedValue;
      return EnumJsonConverter.getName(stagedChoice);
   }

   public boolean hasEnumValue() {
      return this.value instanceof Enum;
   }

   public void setValue(T newValue) {
      T previousCommitted = this.value;
      T previousStaged = this.stagedValue;
      T previousNotificationValue = this.previousValue;

      this.setStagedValue(newValue);
      if (this.numericBoundsEnabled) {
         double requested = ((Number)newValue).doubleValue();
         if (requested < ((Number)this.minimumValue).doubleValue()) {
            this.setStagedValue(this.minimumValue);
         } else if (requested > ((Number)this.maximumValue).doubleValue()) {
            this.setStagedValue(this.maximumValue);
         }
      }

      // A linked setting may reflect the same effective (possibly clamped)
      // value back during notification. Do not notify recursively or mutate
      // staged state. Conflicting re-entry fails before committing a value.
      if (this.dispatchingChangeCallback) {
         T effectiveValue = this.stagedValue;
         this.stagedValue = previousStaged;
         if (Objects.equals(previousCommitted, effectiveValue)) {
            return;
         }
         // Momentary actions reset to the last notified reference inside their
         // own callback. This was already a non-notifying write before the guard.
         if (effectiveValue == previousNotificationValue) {
            this.value = effectiveValue;
            this.stagedValue = effectiveValue;
            return;
         }
         throw new IllegalStateException("Conflicting recursive setting update: " + this.getConfigName());
      }

      this.value = this.stagedValue;
      // Preserve reference-change notifications, including newly boxed numeric values.
      if (this.value != this.previousValue) {
         try {
            this.runChangeCallback();
         } catch (RuntimeException | Error callbackFailure) {
            this.value = previousCommitted;
            this.stagedValue = previousStaged;
            this.previousValue = previousNotificationValue;
            throw callbackFailure;
         }
      }

      this.previousValue = this.value;
   }

   public abstract void parseValue(String serializedValue);

   public void addVisibilityPredicate(Predicate<? super T> predicate) {
      if (this.visibilityPredicate == null) {
         this.visibilityPredicate = predicate;
      } else {
         Predicate<? super T> previous = this.visibilityPredicate;
         Objects.requireNonNull(predicate);
         this.visibilityPredicate = value -> previous.test(value) && predicate.test(value);
      }
   }

   public Setting<T> markAsGroup() {
      this.groupOnly = true;
      this.markVisibilityDependency();
      return this;
   }

   public T getMinimumValue() {
      return this.minimumValue;
   }

   public void setDefaultValue(T defaultValue) {
      this.defaultValue = defaultValue;
   }
}
