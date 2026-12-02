package dev.schizo.client.gui.components;

/** Preserve explanatory text when a fitted setting label needs a full-name tooltip. */
final class SettingTooltipText {
   private SettingTooltipText() {}

   static String withFullLabel(String fullLabel, String existing) {
      if (fullLabel == null || fullLabel.isBlank()) return existing;
      if (existing == null || existing.isBlank()) return fullLabel;
      if (existing.equals(fullLabel)) return existing;
      return fullLabel + "\n\n" + existing;
   }
}
