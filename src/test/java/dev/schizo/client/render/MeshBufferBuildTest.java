package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import org.junit.jupiter.api.Test;

class MeshBufferBuildTest {
   @Test
   void strictBuildRejectsEmptyBatch() {
      try (ByteBufferBuilder storage = new ByteBufferBuilder(256)) {
         BufferBuilder empty = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         assertThrows(IllegalStateException.class, () -> MeshBuffer.finishRequiredBatch(empty));
         assertEquals(storage.nextResultOffset, storage.writeOffset);
      }
   }

   @Test
   void strictBuildFailureDiscardsUnpublishedBytesAndPreservesOutstandingResult() {
      try (ByteBufferBuilder storage = new ByteBufferBuilder(256);
           MeshData previous = MeshBuffer.finishRequiredBatch(completeQuad(storage))) {
         long publishedEnd = storage.nextResultOffset;
         assertTrue(publishedEnd > 0);
         BufferBuilder incomplete = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
         incomplete.addVertex(0, 0, 0); // Missing required color.
         assertTrue(storage.writeOffset > publishedEnd);
         assertThrows(IllegalStateException.class, () -> MeshBuffer.finishRequiredBatch(incomplete));
         assertEquals(publishedEnd, storage.nextResultOffset);
         assertEquals(publishedEnd, storage.writeOffset);
         assertEquals(4, previous.drawState().vertexCount());
         try (MeshData recovered = MeshBuffer.finishRequiredBatch(completeQuad(storage))) {
            assertEquals(4, recovered.drawState().vertexCount());
         }
      }
   }

   @Test
   void fullscreenQuadUsesStrictConstructionAndProducesFourVertices() {
      try (ByteBufferBuilder storage = new ByteBufferBuilder(256)) {
         BufferBuilder vertices = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.POSITION);
         try (MeshData mesh = MeshDrawContext.buildFullscreenQuad(vertices)) {
            assertEquals(4, mesh.drawState().vertexCount());
            assertEquals(storage.nextResultOffset, storage.writeOffset);
         }
      }
   }

   private static BufferBuilder completeQuad(ByteBufferBuilder storage) {
      BufferBuilder builder = new BufferBuilder(storage, Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      builder.addVertex(0, 0, 0).setColor(0xFFFFFFFF);
      builder.addVertex(1, 0, 0).setColor(0xFFFFFFFF);
      builder.addVertex(1, 1, 0).setColor(0xFFFFFFFF);
      builder.addVertex(0, 1, 0).setColor(0xFFFFFFFF);
      return builder;
   }
}
