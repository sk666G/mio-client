/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.awt.Color;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

public class ShaderUniforms {
   private static final FloatBuffer MATRIX_BUFFER;
   private final UniformLocationCache locations;

   public ShaderUniforms(int programId) {
      this.locations = new UniformLocationCache(name -> GL20.glGetUniformLocation(programId, name));
   }

   static {
      MATRIX_BUFFER = BufferUtils.createFloatBuffer(16);
   }

   public void set(String name, int textureUnit, RenderTarget target) {
      int activeTexture = GL13.GL_TEXTURE0 + textureUnit;
      GL13.glActiveTexture(activeTexture);
      GlTexture colorTexture = (GlTexture)target.getColorTexture();
      int textureId = colorTexture.glId();
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      this.set(name, textureUnit);
   }

   public void set(String name, Matrix4f matrix) {
      int location = getLocation(name);
      if (location < 0) return;
      matrix.get(MATRIX_BUFFER);
      GL20.glUniformMatrix4fv(location, false, MATRIX_BUFFER);
   }

   public void set(String name, float value) {
      int location = getLocation(name);
      if (location >= 0) GL20.glUniform1f(location, value);
   }

   public void set(String name, float x, float y) {
      int location = getLocation(name);
      if (location >= 0) GL20.glUniform2f(location, x, y);
   }

   public void set(String name, int value) {
      int location = getLocation(name);
      if (location >= 0) GL20.glUniform1i(location, value);
   }

   public void set(String name, boolean enabled) {
      int location = getLocation(name);
      if (location >= 0) GL20.glUniform1i(location, enabled ? 1 : 0);
   }

   public void set(String name, Color color) {
      int location = getLocation(name);
      if (location < 0) return;
      float normalizedRed = color.getRed();
      normalizedRed /= 255.0F;
      float normalizedGreen = color.getGreen() / 255.0F;
      float normalizedBlue = color.getBlue() / 255.0F;
      float alpha = color.getAlpha() / 255.0F;
      GL20.glUniform4f(location, normalizedRed, normalizedGreen, normalizedBlue, alpha);
   }

   private int getLocation(String name) {
      return this.locations.get(name);
   }
}
