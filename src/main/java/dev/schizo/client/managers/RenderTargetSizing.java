package dev.schizo.client.managers;

/** Tracks the last successful allocation size of a registry-owned render target. */
final class RenderTargetSizing {
   private final int scale;
   private int width;
   private int height;
   private boolean allocated;

   RenderTargetSizing(int scale, int framebufferWidth, int framebufferHeight) {
      this.scale = requireScale(scale);
      this.width = dimension(framebufferWidth, scale);
      this.height = dimension(framebufferHeight, scale);
      this.allocated = true;
   }

   static int requireScale(int scale) {
      if (scale <= 0) throw new IllegalArgumentException("Render target scale must be positive");
      return scale;
   }

   static int dimension(int framebufferSize, int scale) {
      return Math.max(1, framebufferSize / requireScale(scale));
   }

   int width() { return this.width; }
   int height() { return this.height; }

   @FunctionalInterface
   interface Resize {
      void apply(int width, int height);
   }

   void resizeIfNeeded(int framebufferWidth, int framebufferHeight, Resize resize) {
      int nextWidth = dimension(framebufferWidth, this.scale);
      int nextHeight = dimension(framebufferHeight, this.scale);
      if (this.allocated && this.width == nextWidth && this.height == nextHeight) return;
      // A failed resize may have destroyed an old attachment. Do not trust either size until a retry succeeds.
      this.allocated = false;
      resize.apply(nextWidth, nextHeight);
      this.width = nextWidth;
      this.height = nextHeight;
      this.allocated = true;
   }
}
