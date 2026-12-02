/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.renderer.rendertype.RenderType;

public class MeshBuffer implements VertexConsumer {
   private final int initialCapacity;
   private ByteBufferBuilder byteBuffer;
   protected BufferBuilder builder;
   private Mode mode;
   private VertexFormat format;

   public static MeshBuffer create(int capacity) {
      return new MeshBuffer(capacity);
   }

   public BufferBuilder getBuilder() {
      if (this.builder == null) {
         if (this.mode == null
            || this.format == null) {
            throw new IllegalArgumentException("Tried to invoke empty not caching buffer");
         }

         this.builder = new BufferBuilder(
            this.storage(),
            this.mode,
            this.format
         );
      }

      return this.builder;
   }

   public boolean isBuilding() {
      return this.builder != null;
   }

   public MeshData build() {
      if (this.builder == null) {
         throw new IllegalArgumentException("Tried to end empty buffer");
      }

      BufferBuilder batch = this.builder;
      this.builder = null;
      return finishBatch(batch, this.byteBuffer);
   }

   void discardPending() {
      this.builder = null;
      if (this.byteBuffer != null) discardUnpublishedBytes(this.byteBuffer);
   }

   static void discardUnpublishedBytes(ByteBufferBuilder storage) {
      // Earlier MeshData results still own their slices.
      storage.writeOffset = storage.nextResultOffset;
   }

   private static MeshData finishBatch(BufferBuilder batch, ByteBufferBuilder storage) {
      try {
         return batch.build();
      } catch (RuntimeException | Error failure) {
         discardUnpublishedBytes(storage);
         throw failure;
      }
   }

   public static MeshBuffer create() {
      return create(786432);
   }

   @Override
   public VertexConsumer setNormal(float x, float y, float z) {
      return this.getBuilder().setNormal(x, y, z);
   }

   @Override
   public VertexConsumer addVertex(float x, float y, float z) {
      return this.getBuilder().addVertex(x, y, z);
   }

   @Override
   public VertexConsumer setLineWidth(float lineWidth) {
      return this.getBuilder().setLineWidth(lineWidth);
   }

   @Override
   public VertexConsumer setColor(int color) {
      return this.getBuilder().setColor(color);
   }

   @Override
   public VertexConsumer setUv(float u, float v) {
      return this.getBuilder().setUv(u, v);
   }

   protected MeshBuffer(int capacity) {
      if (capacity <= 0) throw new IllegalArgumentException("Positive mesh buffer capacity required");
      this.initialCapacity = capacity;
   }

   /** Allocate on first use; subsequent batches retain the same native storage. */
   private ByteBufferBuilder storage() {
      if (this.byteBuffer == null) {
         this.byteBuffer = new ByteBufferBuilder(this.initialCapacity);
      }
      return this.byteBuffer;
   }

   boolean hasAllocatedStorage() {
      return this.byteBuffer != null;
   }

   public boolean isEmpty() {
      return this.builder == null;
   }

   public MeshBuffer setFormat(
      Mode mode, VertexFormat format
   ) {
      this.mode = mode;
      this.format = format;
      return this;
   }

   public static void draw(BufferBuilder builder) {
      if (builder != null) {
         MeshData mesh = finishBatch(builder, builder.buffer);
         if (mesh != null) {
            MeshDrawContext.draw(mesh);
         }
      }
   }

   public static void draw(MeshBuffer buffer) {
      buffer.draw();
   }

   public BufferBuilder begin(Mode mode, VertexFormat format) {
      this.builder = new BufferBuilder(
         this.storage(), mode, format
      );
      return this.builder;
   }

   public void draw(RenderType renderType) {
      if (this.builder != null) {
         MeshData mesh = this.build();
         if (mesh != null) {
            MeshDrawContext.draw(renderType, mesh);
         }
      }
   }

   @Override
   public VertexConsumer setUv1(int overlayU, int overlayV) {
      return this.getBuilder().setUv1(overlayU, overlayV);
   }

   @Override
   public VertexConsumer setColor(int red, int green, int blue, int alpha) {
      return this.getBuilder().setColor(red, green, blue, alpha);
   }

   @Override
   public VertexConsumer setUv2(int lightU, int lightV) {
      return this.getBuilder().setUv2(lightU, lightV);
   }

   public void draw() {
      if (this.builder != null) {
         // Detach a successfully built batch before drawing it; a failed draw
         // must not leave a completed BufferBuilder queued for a later frame.
         MeshData mesh = this.build();
         if (mesh != null) {
            MeshDrawContext.draw(mesh);
         }
      }
   }

}
