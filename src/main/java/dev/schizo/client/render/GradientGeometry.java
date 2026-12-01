package dev.schizo.client.render;

/** Geometry shared by evenly spaced multi-stop gradients. */
final class GradientGeometry {
   private GradientGeometry() {}

   static float stopOffset(float width, int index, int stopCount) {
      if (stopCount < 2 || index < 0 || index >= stopCount) {
         throw new IllegalArgumentException("Invalid gradient stop");
      }
      return index == stopCount - 1 ? width : width * ((float) index / (stopCount - 1));
   }
}
