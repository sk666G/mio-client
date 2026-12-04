package dev.schizo.client.render;

import java.util.ArrayList;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;

/** Render-thread scope for raw shader program, blend and texture changes. */
final class ShaderDrawState {
   enum Sampling { UNCHANGED, LINEAR, LINEAR_CLAMP }
   private static final ArrayList<Binding> bindings = new ArrayList<>(4);
   private static int count, previousUnit, previousProgram;
   private static boolean active, restoreBlend, previousBlend;

   private ShaderDrawState() {}

   static void begin(boolean changesBlend) {
      if (active) throw new IllegalStateException("Nested shader draw state");
      previousUnit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
      previousProgram = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
      previousBlend = changesBlend && GL11C.glIsEnabled(GL11C.GL_BLEND);
      restoreBlend = changesBlend;
      count = 0;
      active = true;
   }

   static void bind(int unit, int texture, Sampling sampling) {
      if (!active) throw new IllegalStateException("Texture binding outside shader draw");
      GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
      if (count == bindings.size()) bindings.add(new Binding());
      Binding b = bindings.get(count);
      b.unit = unit;
      b.previous = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
      b.texture = texture;
      b.filters = false;
      b.wrap = false;
      count++;
      if (b.previous != texture) GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
      if (sampling != Sampling.UNCHANGED) {
         b.min = read(GL11C.GL_TEXTURE_MIN_FILTER);
         b.mag = read(GL11C.GL_TEXTURE_MAG_FILTER);
         b.filters = true;
         if (sampling == Sampling.LINEAR_CLAMP) {
            b.s = read(GL11C.GL_TEXTURE_WRAP_S);
            b.t = read(GL11C.GL_TEXTURE_WRAP_T);
            b.wrap = true;
         }
         if (b.min != GL11C.GL_LINEAR) write(GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
         if (b.mag != GL11C.GL_LINEAR) write(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
         if (b.wrap) {
            if (b.s != GL13C.GL_CLAMP_TO_EDGE) write(GL11C.GL_TEXTURE_WRAP_S, GL13C.GL_CLAMP_TO_EDGE);
            if (b.t != GL13C.GL_CLAMP_TO_EDGE) write(GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_EDGE);
         }
      }
   }

   static void end() {
      if (!active) return;
      Throwable failure = null;
      try {
         for (int i = count - 1; i >= 0; i--) {
            Binding b = bindings.get(i);
            try {
               GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + b.unit);
               if (b.filters) {
                  GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, b.texture);
                  write(GL11C.GL_TEXTURE_MIN_FILTER, b.min);
                  write(GL11C.GL_TEXTURE_MAG_FILTER, b.mag);
                  if (b.wrap) {
                     write(GL11C.GL_TEXTURE_WRAP_S, b.s);
                     write(GL11C.GL_TEXTURE_WRAP_T, b.t);
                  }
               }
            } catch (RuntimeException | Error error) {
               failure = RenderTargetUtils.combineFailures(failure, error);
            } finally {
               try {
                  GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, b.previous);
               } catch (RuntimeException | Error error) {
                  failure = RenderTargetUtils.combineFailures(failure, error);
               }
            }
         }
         try {
            GL20C.glUseProgram(previousProgram);
         } catch (RuntimeException | Error error) {
            failure = RenderTargetUtils.combineFailures(failure, error);
         }
         if (restoreBlend) {
            try {
               if (previousBlend) GL11C.glEnable(GL11C.GL_BLEND);
               else GL11C.glDisable(GL11C.GL_BLEND);
            } catch (RuntimeException | Error error) {
               failure = RenderTargetUtils.combineFailures(failure, error);
            }
         }
         try {
            GL13C.glActiveTexture(previousUnit);
         } catch (RuntimeException | Error error) {
            failure = RenderTargetUtils.combineFailures(failure, error);
         }
      } finally {
         count = 0;
         active = false;
      }
      if (failure instanceof RuntimeException runtime) throw runtime;
      if (failure instanceof Error error) throw error;
   }

   private static int read(int parameter) {
      return GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, parameter);
   }

   private static void write(int parameter, int value) {
      GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, parameter, value);
   }

   private static final class Binding {
      int unit, previous, texture, min, mag, s, t;
      boolean filters, wrap;
   }
}
