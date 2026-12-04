package dev.schizo.client.modules.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.schizo.client.events.MinecraftDisconnectEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;

class WaypointsModuleSessionTest {
   @Test
   void disableAndDisconnectClearVisibleWaypointSnapshot() throws Exception {
      WaypointsModule module = new WaypointsModule();
      Field visibleWaypoints = WaypointsModule.class.getDeclaredField("visibleWaypoints");
      visibleWaypoints.setAccessible(true);

      visibleWaypoints.set(module, new WaypointRenderWorkload.Snapshot<>(new Object(), List.of("sentinel")));
      module.onDisable();
      assertTrue(((WaypointRenderWorkload.Snapshot<?>)visibleWaypoints.get(module)).entries().isEmpty());

      visibleWaypoints.set(module, new WaypointRenderWorkload.Snapshot<>(new Object(), List.of("sentinel")));
      Method disconnect = WaypointsModule.class.getDeclaredMethod(
         "onMinecraftDisconnectEvent",
         MinecraftDisconnectEvent.class
      );
      disconnect.setAccessible(true);
      disconnect.invoke(module, new MinecraftDisconnectEvent());
      assertTrue(((WaypointRenderWorkload.Snapshot<?>)visibleWaypoints.get(module)).entries().isEmpty());
   }
}
