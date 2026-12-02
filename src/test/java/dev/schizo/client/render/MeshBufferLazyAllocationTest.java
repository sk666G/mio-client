package dev.schizo.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MeshBufferLazyAllocationTest {
   @Test void unusedBuffersDoNotReserveNativeMemoryDuringConfigurationOrCleanup() {
      MeshBuffer buffer = MeshBuffer.create();
      assertFalse(buffer.hasAllocatedStorage());
      assertFalse(buffer.isBuilding());
      assertTrue(buffer.isEmpty());
      assertThrows(IllegalArgumentException.class, buffer::getBuilder);
      assertThrows(IllegalArgumentException.class, buffer::build);
      assertFalse(buffer.hasAllocatedStorage());
      buffer.setFormat(Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      for (int i = 0; i < 1000; i++) {
         buffer.draw();
         buffer.discardPending();
      }
      assertFalse(buffer.hasAllocatedStorage());
      assertTrue(buffer.isEmpty());
   }

   @Test void invalidCapacityIsRejectedBeforeAnyNativeAllocation() {
      assertThrows(IllegalArgumentException.class, () -> MeshBuffer.create(-1));
      assertThrows(IllegalArgumentException.class, () -> MeshBuffer.create(0));
   }
}
