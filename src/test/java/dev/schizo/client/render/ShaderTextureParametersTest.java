package dev.schizo.client.render;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import static org.junit.jupiter.api.Assertions.*;

class ShaderTextureParametersTest {
   @Test void restoresBothWrapModesAndFiltersAcrossRepeatedDraws() {
      var parameters = new ShaderTextureParameters();
      var texture = new HashMap<>(Map.of(
         GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST,
         GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR,
         GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT,
         GL11C.GL_TEXTURE_WRAP_T, GL13C.GL_CLAMP_TO_EDGE));
      for (int i = 0; i < 1000; i++) {
         texture.put(GL11C.GL_TEXTURE_WRAP_T, i % 2 == 0 ? GL11C.GL_REPEAT : GL13C.GL_CLAMP_TO_EDGE);
         var original = Map.copyOf(texture);
         var writes = new AtomicInteger();
         parameters.captureAndApply(texture::get, (key, value) -> {
            writes.incrementAndGet();
            texture.put(key, value);
         });
         assertEquals(i % 2 == 0 ? 3 : 2, writes.get());
         assertEquals(GL11C.GL_LINEAR, texture.get(GL11C.GL_TEXTURE_MIN_FILTER).intValue());
         assertEquals(GL11C.GL_LINEAR, texture.get(GL11C.GL_TEXTURE_MAG_FILTER).intValue());
         assertEquals(GL13C.GL_CLAMP_TO_EDGE, texture.get(GL11C.GL_TEXTURE_WRAP_S).intValue());
         assertEquals(GL13C.GL_CLAMP_TO_EDGE, texture.get(GL11C.GL_TEXTURE_WRAP_T).intValue());
         texture.put(GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
         parameters.restore(texture::put);
         assertEquals(original, texture);
      }
   }

   @Test void capturesAllParametersBeforeMutatingAny() {
      var parameters = new ShaderTextureParameters();
      var reads = new AtomicInteger();
      assertThrows(IllegalStateException.class, () -> parameters.captureAndApply(key -> {
         if (reads.incrementAndGet() == 4) throw new IllegalStateException("read failure");
         return GL11C.GL_NEAREST;
      }, (key, value) -> fail("Partial snapshot must not modify texture")));
   }
}
