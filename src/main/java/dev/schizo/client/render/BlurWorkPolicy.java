package dev.schizo.client.render;

/** A zero-radius mask is an identity operation in blur_mask.frag. */
public final class BlurWorkPolicy {
   private BlurWorkPolicy() {}

   public static boolean hasEffectiveRadius(float radius) {
      return Float.isFinite(radius) && radius > 0;
   }

   public static boolean hasMaskArea(int width, int height) {
      return width > 0 && height > 0;
   }
}
