package dev.schizo.client.gui.components;

/** Preserve explanatory text when a fitted setting label needs a full-name tooltip. */
final class SettingTooltipText {
   private SettingTooltipText() {}

   /** A child control or captured drag must not claim a header label tooltip. */
   static String truncatedLabel(String full, String fitted, boolean headerHovered) {
      return headerHovered && full != null && !full.equals(fitted) ? full : null;
   }

   /** The caller supplies the name including its display separator. */
   static String truncatedPair(String name, String fittedName, String value, String fittedValue) {
      if (java.util.Objects.equals(name, fittedName) && java.util.Objects.equals(value, fittedValue)) return null;
      return name + " " + value;
   }

   /** Numeric rows display separate fields without a colon; add it only in the tooltip. */
   static String numericPair(String name, String fittedName, String value, String fittedValue, boolean idle) {
      if (!idle || (java.util.Objects.equals(name, fittedName) && java.util.Objects.equals(value, fittedValue))) return null;
      return name + ": " + value;
   }

   /** Expose a clipped setting name, not the hidden portion of an arbitrary stored string. */
   static String collapsedTextName(String name, String prefix, String fitted, boolean idle) {
      return idle && fitted != null && !fitted.startsWith(prefix) ? name : null;
   }

   static String withFullLabel(String fullLabel, String existing) {
      if (fullLabel == null || fullLabel.isBlank()) return existing;
      if (existing == null || existing.isBlank()) return fullLabel;
      if (existing.equals(fullLabel)) return existing;
      return fullLabel + "\n\n" + existing;
   }
}
