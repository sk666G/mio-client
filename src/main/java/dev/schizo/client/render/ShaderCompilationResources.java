package dev.schizo.client.render;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Explicit ownership transfer for shader and program handles, independent of the GL driver. */
final class ShaderCompilationResources {
   private ShaderCompilationResources() {}

   @FunctionalInterface
   interface Link {
      void apply(int program, int vertex, int fragment);
   }

   static int compileShader(IntSupplier allocate, IntConsumer compile, IntConsumer delete) {
      int shader = allocate.getAsInt();
      if (shader == 0) throw new IllegalStateException("Failed to create shader.");
      try {
         compile.accept(shader);
         return shader;
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure, () -> delete.accept(shader));
         throw failure;
      }
   }

   static int linkProgram(IntSupplier allocate, IntSupplier vertex, IntSupplier fragment,
                          Link link, IntConsumer deleteShader, IntConsumer deleteProgram) {
      int program = allocate.getAsInt();
      if (program == 0) throw new IllegalStateException("Failed to create program.");
      int vs = 0;
      int fs = 0;
      try {
         vs = vertex.getAsInt();
         fs = fragment.getAsInt();
         link.apply(program, vs, fs);
         // Detach ownership before retirement, so cleanup never deletes a handle twice.
         int retiredVertex = vs;
         vs = 0;
         deleteShader.accept(retiredVertex);
         int retiredFragment = fs;
         fs = 0;
         deleteShader.accept(retiredFragment);
         return program;
      } catch (RuntimeException | Error failure) {
         int ownedVertex = vs;
         int ownedFragment = fs;
         RenderFailureCleanup.suppress(failure,
            () -> { if (ownedVertex != 0) deleteShader.accept(ownedVertex); },
            () -> { if (ownedFragment != 0) deleteShader.accept(ownedFragment); },
            () -> deleteProgram.accept(program));
         throw failure;
      }
   }
}
