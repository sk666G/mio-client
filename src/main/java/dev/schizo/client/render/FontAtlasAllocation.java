package dev.schizo.client.render;

/** Checks structural allocation limits before either Java2D or native mip allocation. */
final class FontAtlasAllocation {
   private FontAtlasAllocation() {}

   static void validate(int size, int maxTextureSize) {
      if (size < 2 || (size & 1) != 0) {
         throw new IllegalArgumentException("Atlas dimensions must be positive and mip-aligned: " + size);
      }
      if (maxTextureSize <= 0 || size > maxTextureSize) {
         throw new IllegalArgumentException("Atlas dimension " + size
            + " exceeds the device texture limit " + maxTextureSize);
      }
      // TYPE_INT_ARGB uses one int per pixel; Java arrays use int indexing.
      if ((long) size * size > Integer.MAX_VALUE) {
         throw new IllegalArgumentException("Atlas pixel count exceeds Java array indexing: " + size);
      }
   }
}
