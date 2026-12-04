package dev.schizo.client.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Caller-owned scratch vectors preserve the original homogeneous projection arithmetic. */
final class LineProjectionMath {
   private LineProjectionMath() {}

   static Vector3f divide(Vector4f clip, Vector3f destination) {
      return destination.set(clip.x, clip.y, clip.z).div(clip.w);
   }

   static Vector3f unproject(Matrix4f inverse, Vector4f clip, float x, float y, Vector3f destination) {
      clip.set(x, y, 0.0F, 1.0F);
      inverse.transform(clip);
      return divide(clip, destination);
   }
}
