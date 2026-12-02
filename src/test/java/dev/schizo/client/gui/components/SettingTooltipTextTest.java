package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SettingTooltipTextTest {
   @Test void truncatedNamesRemainDiscoverableWithoutDescriptions() {
      assertEquals("Long setting name", SettingTooltipText.withFullLabel("Long setting name", null));
      assertEquals("Long setting name", SettingTooltipText.withFullLabel("Long setting name", " "));
   }

   @Test void descriptionsAndCompatibilityWarningsArePreservedVerbatim() {
      String existing = "Description.\n\nMultiplayer review: warning.";
      assertEquals("Long setting name\n\n" + existing,
         SettingTooltipText.withFullLabel("Long setting name", existing));
      assertSame(existing, SettingTooltipText.withFullLabel(null, existing));
      assertSame(existing, SettingTooltipText.withFullLabel(" ", existing));
   }

   @Test void colorPickerHeaderOnlyRevealsTruncatedLabels() {
      assertEquals("Long color name", SettingTooltipText.truncatedLabel("Long color name", "Long...", true));
      assertNull(SettingTooltipText.truncatedLabel("Long color name", "Long...", false));
      assertNull(SettingTooltipText.truncatedLabel("Color", "Color", true));
      assertNull(SettingTooltipText.truncatedLabel(null, "", true));
   }

   @Test void fittedPairsRevealBothOriginalFieldsWhenEitherIsTruncated() {
      assertNull(SettingTooltipText.truncatedPair("Mode:", "Mode:", "Default", "Default"));
      assertEquals("Mode: Default", SettingTooltipText.truncatedPair("Mode:", "Mo...", "Default", "Default"));
      assertEquals("Mode: Default", SettingTooltipText.truncatedPair("Mode:", "Mode:", "Default", "Def..."));
      assertEquals("Mode: Default", SettingTooltipText.truncatedPair("Mode:", "", "Default", ""));
      assertEquals("Mode: Default\n\nDescription", SettingTooltipText.withFullLabel(
         SettingTooltipText.truncatedPair("Mode:", "Mode:", "Default", ""), "Description"));
   }

   @Test void numericPairsRevealExactValuesWithoutInterruptingInputCapture() {
      assertNull(SettingTooltipText.numericPair("Scale", "Scale", "1.25", "1.25", true));
      assertEquals("Scale: 1.25", SettingTooltipText.numericPair("Scale", "Sc...", "1.25", "1.25", true));
      assertEquals("Scale: 1.25", SettingTooltipText.numericPair("Scale", "Scale", "1.25", "", true));
      assertEquals("Limit: Unlimited", SettingTooltipText.numericPair("Limit", "", "Unlimited", "Un...", true));
      assertNull(SettingTooltipText.numericPair("Scale", "", "1.25", "", false));
   }

   @Test void collapsedStringRowsExposeOnlyTheNameWhenItIsClipped() {
      assertEquals("Custom message", SettingTooltipText.collapsedTextName("Custom message",
         "Custom message:", "Custom...", true));
      assertNull(SettingTooltipText.collapsedTextName("Custom message",
         "Custom message:", "Custom message: sec...", true));
      assertNull(SettingTooltipText.collapsedTextName("Custom message",
         "Custom message:", "Custom message:", true));
      assertNull(SettingTooltipText.collapsedTextName("Custom message",
         "Custom message:", "", false));
   }

   @Test void unchangedLabelsDoNotCreateOrDuplicateTooltips() {
      assertNull(SettingTooltipText.withFullLabel(null, null));
      assertEquals("Name", SettingTooltipText.withFullLabel("Name", "Name"));
   }
}
