/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;

public class ShaderStageRenderState implements RenderState {
   public static final ShaderStageRenderState INSTANCE = new ShaderStageRenderState();
   private ShaderStage stage;
   private int inputTextureId = -1;

   private ShaderStageRenderState() {}

   public void configure(ShaderStage stage, int inputTextureId) {
      this.stage = stage;
      this.inputTextureId = inputTextureId;
   }

   @Override
   public void apply(boolean entering) {
      if (!entering) {
         ShaderDrawState.end();
         return;
      }
      ShaderDrawState.begin(true);
      try {
         if (this.inputTextureId != -1) {
            ShaderDrawState.bind(15, this.inputTextureId, ShaderDrawState.Sampling.LINEAR_CLAMP);
         }
         GL20C.glUseProgram(this.stage.getProgram().programId());
         GL11C.glDisable(GL11C.GL_BLEND);
         this.stage.updateUniforms();
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, ShaderDrawState::end);
         throw failure;
      }
   }
}
