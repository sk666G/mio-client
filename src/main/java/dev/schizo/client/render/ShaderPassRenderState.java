/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import org.lwjgl.opengl.GL20C;

public class ShaderPassRenderState implements RenderState {
   public static final ShaderPassRenderState INSTANCE = new ShaderPassRenderState();
   private ShaderPass pass;
   private int inputTextureId = -1;

   private ShaderPassRenderState() {}

   public void configure(ShaderPass pass) {
      configure(pass, -1);
   }

   public void configure(ShaderPass pass, int inputTextureId) {
      this.pass = pass;
      this.inputTextureId = inputTextureId;
   }

   @Override
   public void apply(boolean entering) {
      if (!entering) {
         ShaderDrawState.end();
         return;
      }
      ShaderDrawState.begin(false);
      try {
         if (this.inputTextureId != -1) {
            ShaderDrawState.bind(15, this.inputTextureId, ShaderDrawState.Sampling.LINEAR_CLAMP);
         }
         GL20C.glUseProgram(this.pass.getProgram().programId());
         this.pass.updateUniforms();
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, ShaderDrawState::end);
         throw failure;
      }
   }
}
