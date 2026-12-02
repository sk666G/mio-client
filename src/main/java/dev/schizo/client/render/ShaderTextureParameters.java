package dev.schizo.client.render;

import java.util.function.IntUnaryOperator;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/** Snapshot all four sampling parameters modified by a shader stage. */
final class ShaderTextureParameters {
   private static final int[] PARAMETERS = {
      GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_TEXTURE_MAG_FILTER,
      GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T
   };
   private static final int[] DESIRED = {
      GL11C.GL_LINEAR, GL11C.GL_LINEAR,
      GL13C.GL_CLAMP_TO_EDGE, GL13C.GL_CLAMP_TO_EDGE
   };
   private final int[] previous = new int[PARAMETERS.length];

   @FunctionalInterface
   interface Write {
      void set(int parameter, int value);
   }

   void captureAndApply(IntUnaryOperator read, Write write) {
      // Read the complete snapshot before making any changes.
      for (int i = 0; i < PARAMETERS.length; i++) {
         this.previous[i] = read.applyAsInt(PARAMETERS[i]);
      }
      for (int i = 0; i < PARAMETERS.length; i++) {
         if (this.previous[i] != DESIRED[i]) write.set(PARAMETERS[i], DESIRED[i]);
      }
   }

   void restore(Write write) {
      // The draw may change parameters as well; restore the entire snapshot.
      for (int i = 0; i < PARAMETERS.length; i++) {
         write.set(PARAMETERS[i], this.previous[i]);
      }
   }
}
