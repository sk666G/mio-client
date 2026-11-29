package dev.schizo.client.render;

/** Checks structural allocation limits before either Java2D or native mip allocation. */
final class FontAtlasAllocation {
   // Largest even square whose pixel count fits Java array indexing.
   private static final int MAX_STRUCTURAL_DIMENSION = 46340;

   private FontAtlasAllocation() {}

   /** Align a nonnegative packing extent before narrowing to int. */
   static int alignDimension(long extent) {
      if (extent < 0 || extent > MAX_STRUCTURAL_DIMENSION) {
         throw new IllegalArgumentException("Invalid atlas packing extent: " + extent);
      }
      return (int)((extent + 1) / 2 * 2);
   }

   /** Preserve the estimate's extra pixel and mip alignment without narrowing overflow. */
   static int estimatedDimension(double estimate) {
      if (!Double.isFinite(estimate) || estimate < 0 || estimate > MAX_STRUCTURAL_DIMENSION - 1) {
         throw new IllegalArgumentException("Invalid atlas estimate: " + estimate);
      }
      return alignDimension((long)Math.ceil(estimate) + 1);
   }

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
