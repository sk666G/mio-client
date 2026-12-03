package dev.schizo.client.modules.misc;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.settings.options.DimensionType;
import org.junit.jupiter.api.Test;

class CoordLoggerModuleLifecycleTest {
   @Test
   void disableClearsCachedCoordinates() {
      CoordLoggerModule module = new CoordLoggerModule();
      module.cacheCoordinates(12, 64, -8, DimensionType.OVERWORLD);

      assertNotNull(module.snapshotCoordinates());

      module.onDisable();

      assertNull(module.snapshotCoordinates());
   }

   @Test
   void enableStartsWithFreshSessionCache() {
      CoordLoggerModule module = new CoordLoggerModule();
      module.cacheCoordinates(1, 2, 3, DimensionType.THE_NETHER);

      module.onEnable();

      assertNull(module.snapshotCoordinates());
   }

   @Test
   void capturedSnapshotDoesNotChangeWhenCacheChanges() {
      CoordLoggerModule module = new CoordLoggerModule();
      module.cacheCoordinates(10, 70, 20, DimensionType.OVERWORLD);
      CoordLoggerModule.CoordinateSnapshot snapshot = module.snapshotCoordinates();

      module.cacheCoordinates(-30, 55, 90, DimensionType.THE_END);

      assertNotNull(snapshot);
      assertEquals(10, snapshot.x());
      assertEquals(70, snapshot.y());
      assertEquals(20, snapshot.z());
      assertEquals(DimensionType.OVERWORLD, snapshot.dimension());
   }

   @Test
   void coordinateSnapshotRetainsItsWorldAndPlayerIdentity() {
      CoordLoggerModule module = new CoordLoggerModule();
      Object level = new Object();
      Object player = new Object();

      module.cacheCoordinates(12, 64, -8, DimensionType.OVERWORLD, level, player);

      CoordLoggerModule.CoordinateSnapshot snapshot = module.snapshotCoordinates();
      assertNotNull(snapshot);
      assertSame(level, snapshot.level());
      assertSame(player, snapshot.player());
   }

   @Test
   void activationAndShutdownAdvanceDeferredWorkGeneration() {
      CoordLoggerModule module = new CoordLoggerModule();
      long initialGeneration = module.lifecycleGeneration();

      module.onEnable();
      long enabledGeneration = module.lifecycleGeneration();
      assertTrue(enabledGeneration > initialGeneration);

      module.onDisable();
      assertTrue(module.lifecycleGeneration() > enabledGeneration);
      assertNull(module.snapshotCoordinates());
   }

   @Test
   void deferredSaveRequiresTheSameActivationAndWorldSession() {
      CoordLoggerModule module = new CoordLoggerModule();
      Object level = new Object();
      Object player = new Object();
      module.enable();
      try {
         module.cacheCoordinates(12, 64, -8, DimensionType.OVERWORLD, level, player);
         CoordLoggerModule.CoordinateSnapshot snapshot = module.snapshotCoordinates();
         long generation = module.lifecycleGeneration();

         assertTrue(module.isCurrentDeferredSave(snapshot, generation, level, player, false));
         assertFalse(module.isCurrentDeferredSave(snapshot, generation, new Object(), player, false));
         assertFalse(module.isCurrentDeferredSave(snapshot, generation, level, new Object(), false));
         assertFalse(module.isCurrentDeferredSave(snapshot, generation, null, null, false));
      } finally {
         module.disable();
      }
   }

   @Test
   void disconnectSaveCanFinishAfterWorldTeardownButNotAfterReconnect() {
      CoordLoggerModule module = new CoordLoggerModule();
      Object level = new Object();
      Object player = new Object();
      module.enable();
      try {
         module.cacheCoordinates(12, 64, -8, DimensionType.OVERWORLD, level, player);
         CoordLoggerModule.CoordinateSnapshot snapshot = module.snapshotCoordinates();
         long generation = module.lifecycleGeneration();

         assertTrue(module.isCurrentDeferredSave(snapshot, generation, null, null, true));
         assertFalse(module.isCurrentDeferredSave(snapshot, generation, new Object(), new Object(), true));
      } finally {
         module.disable();
      }
   }

   @Test
   void oldDeferredSaveIsRejectedAfterDisableAndReenable() {
      CoordLoggerModule module = new CoordLoggerModule();
      Object level = new Object();
      Object player = new Object();
      module.enable();
      long oldGeneration = module.lifecycleGeneration();
      CoordLoggerModule.CoordinateSnapshot oldSnapshot = new CoordLoggerModule.CoordinateSnapshot(
         12, 64, -8, DimensionType.OVERWORLD, level, player
      );

      module.disable();
      module.enable();
      try {
         module.cacheCoordinates(13, 65, -9, DimensionType.OVERWORLD, level, player);
         assertFalse(module.isCurrentDeferredSave(oldSnapshot, oldGeneration, level, player, false));
      } finally {
         module.disable();
      }
   }
}
