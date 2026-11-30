/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.managers.RenderTargetRegistry;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.function.Supplier;

public final class GlowyShaderPipeline extends ShaderPipeline {
   private static final Supplier<RenderTarget> HORIZONTAL_TARGET = RenderTargetRegistry.createLazyRenderTarget("zio_glow_horizontal", 2);
   private static final Supplier<RenderTarget> VERTICAL_TARGET = RenderTargetRegistry.createLazyRenderTarget("zio_glow_vertical", 2);

   private static RenderTarget horizontalTarget() {
      return HORIZONTAL_TARGET.get();
   }

   private static RenderTarget verticalTarget() {
      return VERTICAL_TARGET.get();
   }

   public GlowyShaderPipeline() {
      super(MaskShaderRenderer.maskTarget());
      // Resolve registry-owned targets before compiling so allocation failures cannot leak a program.
      RenderTarget vertical = verticalTarget();
      RenderTarget horizontal = horizontalTarget();
      CompiledShaderProgram program = CompiledShaderProgram.fromResources("base.vert", "multi/glowy.frag");
      try {
         this.addStage(new GlowStage(program, vertical, 0, true));
         this.addStage(new GlowStage(program, horizontal, 0, false));
         this.addStage(new GlowStage(program, vertical, 1, false));
         this.enableOutputBlending();
         this.enableLinearOutputFiltering();
      } catch (RuntimeException | Error failure) {
         try { program.delete(); }
         catch (RuntimeException | Error cleanup) {
            if (cleanup != failure) failure.addSuppressed(cleanup);
         }
         throw failure;
      }
   }

   private static final class GlowStage extends RenderTargetShaderStage {
      private final int pass;
      private final boolean downsample;

      private GlowStage(CompiledShaderProgram program, RenderTarget outputTarget, int pass, boolean downsample) {
         super(program, outputTarget);
         this.pass = pass;
         this.downsample = downsample;
      }

      @Override
      public void updateUniforms() {
         super.updateUniforms();
         int width = (int)Math.ceil(MaskShaderRenderer.getBlurWidth() * ClientAccess.schizoMinecraft.getWindow().getGuiScale() * 2.0F / 2.0F);
         this.uniforms.set("u_Pass", this.pass);
         this.uniforms.set("u_Width", this.downsample ? 0 : width);
         this.uniforms.set("u_Sigma", width / 3.0F);
         this.uniforms.set("u_Bloom", MaskShaderRenderer.getBloom());
         this.uniforms.set("u_Opacity", MaskShaderRenderer.getOpacity());
      }
   }
}
