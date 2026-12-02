package dev.schizo.client.modules.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ArmorModuleTest {
   @Test
   void fixedArmorSlotsRemainStableAcrossEveryEquipmentCombination() {
      for (int mask = 0; mask < 16; mask++) {
         int occupiedBefore = 0;
         for (int slot = 3; slot >= 0; slot--) {
            if ((mask & (1 << slot)) == 0) continue;
            assertEquals(15 + (3 - slot) * 18,
               ArmorModule.armorSlotOffset(slot, occupiedBefore, true));
            assertEquals(15 + occupiedBefore * 18,
               ArmorModule.armorSlotOffset(slot, occupiedBefore, false));
            occupiedBefore++;
         }
      }
   }

   @Test
   void fullEquipmentHasIdenticalPositionsInBothLayouts() {
      for (int slot = 3; slot >= 0; slot--) {
         assertEquals(ArmorModule.armorSlotOffset(slot, 3 - slot, false),
            ArmorModule.armorSlotOffset(slot, 3 - slot, true));
      }
   }

   @Test
   void formatsPlainDurabilityWithoutTemporaryPercentRemoval() {
      assertEquals("73", ArmorModule.formatDurabilityText(73, false));
      assertEquals("0", ArmorModule.formatDurabilityText(0, false));
      assertEquals("-5", ArmorModule.formatDurabilityText(-5, false));
   }

   @Test
   void appendsPercentageOnlyWhenEnabled() {
      assertEquals("73%", ArmorModule.formatDurabilityText(73, true));
      assertEquals("100%", ArmorModule.formatDurabilityText(100, true));
   }
}
