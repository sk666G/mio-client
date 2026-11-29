/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class MeshDrawContext {
   private static final MeshBuffer SHARED_BUFFER = MeshBuffer.create();
   private static RenderType currentRenderType;

   public static RenderType getRenderType() {
      return currentRenderType;
   }

   public static void draw(MeshData mesh) {
      draw(getRenderType(), mesh);
   }

   static void draw(RenderType renderType, MeshData mesh) {
      // RenderType closes submitted results, but its setup can fail before that cleanup starts.
      // Closing its backing results again is safe.
      try (mesh) {
         RenderSystem.assertOnRenderThread();
         renderType.draw(mesh);
      }
   }

   public static void setRenderType(RenderType renderType) {
      currentRenderType = renderType;
   }

   public static void draw(BufferBuilder builder) {
      draw(MeshBuffer.finishRequiredBatch(builder));
   }

   public static MeshBuffer getBuffer() {
      return SHARED_BUFFER;
   }
}
