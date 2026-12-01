package dev.schizo.client.modules.hud;

/** Pure graph projection and sequential circular-buffer traversal. */
final class FrameTimeGraphGeometry {
   private FrameTimeGraphGeometry() {}

   static float sampleY(float sample, int height, float ceiling) {
      if (!Float.isFinite(ceiling) || ceiling <= 0F || height <= 2) return 1F;
      float bounded = Float.isFinite(sample) ? Math.clamp(sample, 0F, ceiling) : ceiling;
      return 1F + (height - 2) * (1F - bounded / ceiling);
   }

   /** The newest retained sample always occupies the rightmost graph column. */
   static int firstSampleX(int width, int sampleCount) {
      return (int)Math.max(0L, (long)Math.max(0, width) - Math.max(0, sampleCount));
   }

   /** The caller supplies an index inside a nonempty ring. */
   static int nextIndex(int index, int capacity) {
      return index + 1 == capacity ? 0 : index + 1;
   }
}
