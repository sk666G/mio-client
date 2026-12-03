package dev.schizo.client.modules.render;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.settings.options.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class LogoutSpotsLifecycleTest {
   @Test
   void queuedRemovalRequiresTheSameEnabledWorldAndPlayerSession() {
      Object level = new Object();
      Object player = new Object();

      assertTrue(LogoutSpotsModule.ownsQueuedSessionAction(
         true, 3L, 3L, level, level, player, player
      ));
      assertFalse(LogoutSpotsModule.ownsQueuedSessionAction(
         false, 3L, 3L, level, level, player, player
      ));
      assertFalse(LogoutSpotsModule.ownsQueuedSessionAction(
         true, 3L, 4L, level, level, player, player
      ));
      assertFalse(LogoutSpotsModule.ownsQueuedSessionAction(
         true, 3L, 3L, level, new Object(), player, player
      ));
      assertFalse(LogoutSpotsModule.ownsQueuedSessionAction(
         true, 3L, 3L, level, level, player, new Object()
      ));
   }

   @Test
   void disconnectSessionResetDropsStoredSpotSnapshots() {
      LogoutSpotsModule module = new LogoutSpotsModule();
      LogoutSpotsModule.LogoutSpot spot = new LogoutSpotsModule.LogoutSpot(
         1L,
         null,
         DimensionType.OVERWORLD,
         20,
         0,
         Vec3.ZERO,
         null,
         "server",
         false
      );

      module.putSpot("player", spot);
      assertSame(spot, module.getSpot("player"));

      long beforeReset = module.sessionGeneration();
      module.clearSessionState();

      assertTrue(module.sessionGeneration() > beforeReset);
      assertNull(module.getSpot("player"));
   }
}
