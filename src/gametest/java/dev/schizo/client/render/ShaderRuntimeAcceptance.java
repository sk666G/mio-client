package dev.schizo.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20;

/** Driver-backed acceptance for shader resource and texture sampling ownership. */
public final class ShaderRuntimeAcceptance {
   private ShaderRuntimeAcceptance() {}

   public static void verify() {
      RenderSystem.assertOnRenderThread();
      verifyLinkedProgramOwnership();
      verifyTextureSamplingRestoration();
      verifyDrawScopeRestoration();
      verifyGuiBatchRenderTypeOwnership();
      dev.schizo.client.ClientAccess.logger.info("Shader runtime acceptance: linked program ownership and texture sampling restoration passed.");
   }

   private static void verifyLinkedProgramOwnership() {
      for (int attempt = 0; attempt < 3; attempt++) {
         var program = CompiledShaderProgram.fromResources("base.vert", "multi/blur_mask.frag");
         int id = program.programId();
         try {
            if (!GL20.glIsProgram(id) || GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == 0) {
               throw new IllegalStateException("Shader compiler did not return a live linked program");
            }
            if (GL20.glGetProgrami(id, GL20.GL_ATTACHED_SHADERS) != 0) {
               throw new IllegalStateException("Linked program retained shader attachments");
            }
            if (GL20.glGetUniformLocation(id, "u_Width") < 0) {
               throw new IllegalStateException("Linked blur program lost its active width uniform");
            }
         } finally {
            program.delete();
         }
         if (GL20.glIsProgram(id)) {
            throw new IllegalStateException("Unbound test program remained live after deletion");
         }
      }
   }

   private static void verifyTextureSamplingRestoration() {
      int previous = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
      int texture = GL11C.glGenTextures();
      if (texture == 0) throw new IllegalStateException("Could not allocate test texture");
      try {
         GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
         var snapshot = new ShaderTextureParameters();
         for (int attempt = 0; attempt < 3; attempt++) {
            snapshot.captureAndApply(
               key -> GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, key),
               (key, value) -> GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, key, value));
            try {
               requireParameter(GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
               requireParameter(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
               requireParameter(GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_EDGE);
               requireParameter(GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_EDGE);
            } finally {
               snapshot.restore((key, value) -> GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, key, value));
            }
            requireParameter(GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
            requireParameter(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            requireParameter(GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
            requireParameter(GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
         }
      } finally {
         GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previous);
         GL11C.glDeleteTextures(texture);
      }
   }

   private static void verifyDrawScopeRestoration() {
      int originalUnit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
      boolean originalBlend = GL11C.glIsEnabled(GL11C.GL_BLEND);
      int[] units = {7, 14, 15, 16};
      int[] previous = new int[units.length];
      for (int i = 0; i < units.length; i++) {
         GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + units[i]);
         previous[i] = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
      }
      int texture = GL11C.glGenTextures();
      var shader = CompiledShaderProgram.fromResources("base.vert", "multi/blur_mask.frag");
      try {
         GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
         GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
         GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previous[3]);
         for (int attempt = 0; attempt < 4; attempt++) {
            boolean blend = attempt % 2 == 0;
            if (blend) GL11C.glEnable(GL11C.GL_BLEND);
            else GL11C.glDisable(GL11C.GL_BLEND);
            GL13C.glActiveTexture(GL13C.GL_TEXTURE3);
            int program = GL11C.glGetInteger(org.lwjgl.opengl.GL20C.GL_CURRENT_PROGRAM);
            ShaderDrawState.begin(true);
            try {
               ShaderDrawState.bind(15, texture, ShaderDrawState.Sampling.LINEAR_CLAMP);
               requireParameter(GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_EDGE);
               ShaderDrawState.bind(7, texture, ShaderDrawState.Sampling.UNCHANGED);
               ShaderDrawState.bind(14, texture, ShaderDrawState.Sampling.UNCHANGED);
               ShaderDrawState.bind(16, texture, ShaderDrawState.Sampling.LINEAR);
               GL20.glUseProgram(shader.programId());
               GL11C.glDisable(GL11C.GL_BLEND);
            } finally {
               ShaderDrawState.end();
            }
            if (GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE) != GL13C.GL_TEXTURE3
               || GL11C.glIsEnabled(GL11C.GL_BLEND) != blend
               || GL11C.glGetInteger(org.lwjgl.opengl.GL20C.GL_CURRENT_PROGRAM) != program) {
               throw new IllegalStateException("Shader draw leaked program, blend or active texture");
            }
            for (int i = 0; i < units.length; i++) {
               GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + units[i]);
               if (GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D) != previous[i]) {
                  throw new IllegalStateException("Shader draw leaked texture unit " + units[i]);
               }
            }
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
            requireParameter(GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
            requireParameter(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            requireParameter(GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
            requireParameter(GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previous[3]);
         }
      } finally {
         for (int i = 0; i < units.length; i++) {
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + units[i]);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previous[i]);
         }
         GL11C.glDeleteTextures(texture);
         shader.delete();
         if (originalBlend) GL11C.glEnable(GL11C.GL_BLEND);
         else GL11C.glDisable(GL11C.GL_BLEND);
         GL13C.glActiveTexture(originalUnit);
      }
   }

   private static void verifyGuiBatchRenderTypeOwnership() {
      var previous = MeshDrawContext.getRenderType();
      var sentinel = ClientRenderTypes.worldFill();
      MeshDrawContext.setRenderType(sentinel);
      try {
         GuiDrawUtils.flush(false);
         if (MeshDrawContext.getRenderType() != sentinel) {
            throw new IllegalStateException("GUI batch replaced caller's render type");
         }
      } finally {
         MeshDrawContext.setRenderType(previous);
      }
   }

   private static void requireParameter(int parameter, int expected) {
      int actual = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, parameter);
      if (actual != expected) {
         throw new IllegalStateException("Unexpected GL texture parameter " + parameter
            + ": expected " + expected + ", got " + actual);
      }
   }
}
