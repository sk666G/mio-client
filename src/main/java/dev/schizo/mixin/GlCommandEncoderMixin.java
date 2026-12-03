/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import dev.schizo.client.managers.RenderStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GlCommandEncoder.class)
public class GlCommandEncoderMixin {
   @WrapOperation(method = "drawFromBuffers", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_drawElements(IIIJ)V"))
   private void schizo$drawElements(int mode, int count, int type, long offset, Operation<Void> original) {
      if (RenderStateManager.isActive()) {
         RenderStateManager.drawWithRegistered(() -> original.call(mode, count, type, offset));
      } else {
         original.call(mode, count, type, offset);
      }
   }

   @WrapOperation(method = "drawFromBuffers", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_drawArrays(III)V"))
   private void schizo$drawArrays(int mode, int first, int count, Operation<Void> original) {
      if (RenderStateManager.isActive()) {
         RenderStateManager.drawWithRegistered(() -> original.call(mode, first, count));
      } else {
         original.call(mode, first, count);
      }
   }
}
