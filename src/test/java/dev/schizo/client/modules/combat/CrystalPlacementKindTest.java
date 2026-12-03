package dev.schizo.client.modules.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class CrystalPlacementKindTest {
   @Test
   void visibleCandidatesKeepNormalPriority() {
      assertEquals(CrystalPlacementKind.NONE, CrystalPlacementKind.forVisibility(true));
   }

   @Test
   void wallObscuredCandidatesUseRaytracePriority() {
      assertEquals(CrystalPlacementKind.RAYTRACE, CrystalPlacementKind.forVisibility(false));
   }

   @Test
   void visibleCandidatesOutrankWallObscuredCandidatesEvenWhenDamageIsLower() {
      CrystalPlacementResult visible = new CrystalPlacementResult(
         new BlockPos(0, 0, 0), null, 4.0D, CrystalPlacementKind.forVisibility(true));
      CrystalPlacementResult obscured = new CrystalPlacementResult(
         new BlockPos(1, 0, 0), null, 12.0D, CrystalPlacementKind.forVisibility(false));

      assertSame(visible, visible.selectBetterPlacement(obscured));
      assertSame(visible, obscured.selectBetterPlacement(visible));
   }
}
