package dev.schizo.client.modules.hud;

import net.minecraft.ChatFormatting;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EffectHudRowTest {
   @Test void preservesExistingDurationAndAmplifierPresentation() {
      String white = ChatFormatting.WHITE.toString();
      assertEquals("Speed " + white + "1:23", EffectHudRow.formatLabel("Speed", 0, "01:23"));
      assertEquals("Speed 2 " + white + "9:59", EffectHudRow.formatLabel("Speed", 1, "9:59"));
      assertEquals("Haste 3 " + white + "∞", EffectHudRow.formatLabel("Haste", 2, "∞"));
      assertEquals("Speed " + white + "0:05", EffectHudRow.formatLabel("Speed", 0, "00:05"));
      assertEquals("Speed " + white, EffectHudRow.formatLabel("Speed", 0, ""));
   }
}
