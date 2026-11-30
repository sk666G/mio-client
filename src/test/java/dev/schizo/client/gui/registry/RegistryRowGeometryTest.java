package dev.schizo.client.gui.registry;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RegistryRowGeometryTest {
   @Test void selectedItemsRemainVisibleWhileSearchingAvailableEntries() {
      assertTrue(RegistryRowGeometry.visible(true, false, false));
      assertFalse(RegistryRowGeometry.visible(true, true, true));
      assertFalse(RegistryRowGeometry.visible(false, false, true));
      assertTrue(RegistryRowGeometry.visible(false, true, true));
      assertFalse(RegistryRowGeometry.visible(false, true, false));
   }

   @Test void filteredRowsConsumeNoLayoutSpace() {
      assertEquals(0, RegistryRowGeometry.height(false, 12));
      assertEquals(16, RegistryRowGeometry.height(true, 9));
      assertEquals(24, RegistryRowGeometry.height(true, 20));
   }

   @Test void clippedRowsAndSharedEdgesHaveOneHitTarget() {
      assertFalse(RegistryRowGeometry.hit(false, 20, 45, 10, 100, 40, 16, 40, 60));
      assertFalse(RegistryRowGeometry.hit(true, 20, 39, 10, 100, 30, 16, 40, 60));
      assertTrue(RegistryRowGeometry.hit(true, 20, 40, 10, 100, 30, 16, 40, 60));
      assertFalse(RegistryRowGeometry.hit(true, 20, 46, 10, 100, 30, 16, 40, 60));
      assertTrue(RegistryRowGeometry.hit(true, 20, 46, 10, 100, 46, 16, 40, 60));
      assertFalse(RegistryRowGeometry.hit(true, 20, 60, 10, 100, 46, 16, 40, 60));
      assertFalse(RegistryRowGeometry.hit(true, Double.NaN, 45, 10, 100, 40, 16, 40, 60));
   }
}
