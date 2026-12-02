/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import org.lwjgl.opengl.GL20;

public record CompiledShaderProgram(int programId) {

   public void delete() {
      int programId = this.programId;
      GL20.glDeleteProgram(programId);
   }

   public static CompiledShaderProgram fromResources(String vertexResource, String fragmentResource) {
      String vertexSource = RenderTargetUtils.readShaderSource(vertexResource);
      String fragmentSource = RenderTargetUtils.readShaderSource(fragmentResource);
      return compile(vertexSource, fragmentSource);
   }

   private static int compileShader(String source, int shaderType) {
      StringBuilder sourceBuilder = new StringBuilder(source);
      if (shaderType == GL20.GL_FRAGMENT_SHADER) {
         int main = sourceBuilder.indexOf("void main(");
         if (main < 0) main = sourceBuilder.indexOf("void main (");
         if (main >= 0) {
            String utilitySource = RenderTargetUtils.readShaderSource("util/util.frag");
            if (source.contains("u_Overlay")) {
               utilitySource += RenderTargetUtils.readShaderSource("util/blur_util.frag");
            }
            sourceBuilder.insert(main, utilitySource + "\n");
         }
      }
      return ShaderCompilationResources.compileShader(
         () -> GL20.glCreateShader(shaderType), shaderId -> {
            GL20.glShaderSource(shaderId, sourceBuilder);
            GL20.glCompileShader(shaderId);
            if (GL20.glGetShaderi(shaderId, GL20.GL_COMPILE_STATUS) == 0) {
               throw new ShaderCompilationException(formatCompileFailure(sourceBuilder, shaderId));
            }
         }, GL20::glDeleteShader);
   }

   private static String formatCompileFailure(StringBuilder sourceBuilder, int shaderId) {
      String diagnosticSource = sourceBuilder.toString();
      String diagnostic = ShaderDiagnostics.formatCompileLog(diagnosticSource, shaderId);
      return "Failed to compile shader:\n" + diagnostic;
   }

   private static void linkProgram(int programId, int vertexShader, int fragmentShader) {
      GL20.glAttachShader(programId, vertexShader);
      GL20.glAttachShader(programId, fragmentShader);
      GL20.glLinkProgram(programId);
      if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) == 0) {
         throw new ShaderCompilationException("Failed to link shader program:\n" + GL20.glGetProgramInfoLog(programId));
      }
      // A linked program no longer needs its attached shader objects.
      GL20.glDetachShader(programId, vertexShader);
      GL20.glDetachShader(programId, fragmentShader);
   }

   public static CompiledShaderProgram compile(String vertexSource, String fragmentSource) {
      int programId = ShaderCompilationResources.linkProgram(
         GL20::glCreateProgram,
         () -> compileShader(vertexSource, GL20.GL_VERTEX_SHADER),
         () -> compileShader(fragmentSource, GL20.GL_FRAGMENT_SHADER),
         CompiledShaderProgram::linkProgram, GL20::glDeleteShader, GL20::glDeleteProgram);
      return new CompiledShaderProgram(programId);
   }
}
