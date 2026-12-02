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

   @Test void unchangedLabelsDoNotCreateOrDuplicateTooltips() {
      assertNull(SettingTooltipText.withFullLabel(null, null));
      assertEquals("Name", SettingTooltipText.withFullLabel("Name", "Name"));
   }
}
