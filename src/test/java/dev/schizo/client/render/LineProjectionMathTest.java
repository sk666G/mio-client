package dev.schizo.client.render;

import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LineProjectionMathTest {
   @Test
   void reusedDestinationsPreserveOriginalFloatResults() {
      Random random = new Random(0x5C4120L);
      Vector4f scratch = new Vector4f();
      Vector3f origin = new Vector3f(), target = new Vector3f();
      for (int i = 0; i < 10_000; i++) {
         Matrix4f inverse = new Matrix4f().perspective(0.8F + random.nextFloat(), 0.5F + random.nextFloat() * 2, 0.1F, 100F)
            .rotateY(random.nextFloat()).invert();
         float x = random.nextFloat() * 2 - 1, y = random.nextFloat() * 2 - 1;
         Vector3f oldOrigin = legacy(inverse, 0, 0);
         Vector3f oldTarget = legacy(inverse, x, y);
         assertSame(origin, LineProjectionMath.unproject(inverse, scratch, 0, 0, origin));
         assertSame(target, LineProjectionMath.unproject(inverse, scratch, x, y, target));
         assertBits(oldOrigin, origin);
         assertBits(oldTarget, target);
      }
   }

   @Test
   void homogeneousDivideUsesTheCallerOwnedVector() {
      Vector4f clip = new Vector4f(2, -3, 4, -7);
      Vector3f out = new Vector3f();
      assertSame(out, LineProjectionMath.divide(clip, out));
      assertBits(new Vector3f(clip.x, clip.y, clip.z).div(clip.w), out);
   }

   private static Vector3f legacy(Matrix4f inverse, float x, float y) {
      Vector4f clip = inverse.transform(new Vector4f(x, y, 0, 1));
      return new Vector3f(clip.x, clip.y, clip.z).div(clip.w);
   }

   private static void assertBits(Vector3f expected, Vector3f actual) {
      assertEquals(Float.floatToIntBits(expected.x), Float.floatToIntBits(actual.x));
      assertEquals(Float.floatToIntBits(expected.y), Float.floatToIntBits(actual.y));
      assertEquals(Float.floatToIntBits(expected.z), Float.floatToIntBits(actual.z));
   }
}
