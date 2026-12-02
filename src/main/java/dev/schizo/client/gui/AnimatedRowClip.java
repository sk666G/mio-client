package dev.schizo.client.gui;

/** Half-open row clipping shared by animated body drawing and new pointer presses. */
public final class AnimatedRowClip {
   private AnimatedRowClip() {}

   /** The same pixel extent for rendering and input during expansion and collapse. */
   public static int bodyHeight(float animatedHeight, int headerHeight) {
      if (!Float.isFinite(animatedHeight) || headerHeight < 0) return 0;
      return Math.max(0, Math.max(0, (int)animatedHeight) - headerHeight);
   }

   public static boolean intersects(int top, int height, int clipTop, int clipBottom) {
      return height > 0 && clipBottom > clipTop
         && top < clipBottom && (long)top + height > clipTop;
   }

   /** Conservative draw culling: shadows and hover offsets can extend beyond a row. */
   public static boolean outsideWithBleed(int top, int height, int clipTop, int clipBottom, int bleed) {
      if (height <= 0 || clipBottom <= clipTop) return true;
      long margin = Math.max(0, bleed);
      return (long)top + height + margin <= clipTop || (long)top - margin >= clipBottom;
   }

   /** Captured or side-effectful editors must keep their render lifecycle even outside the clip. */
   public static boolean shouldCull(boolean eligible, int top, int height, int clipTop, int clipBottom, int bleed) {
      return eligible && outsideWithBleed(top, height, clipTop, clipBottom, bleed);
   }

   public static boolean contains(double x, double y, int left, int width,
                                  int top, int height, int clipTop, int clipBottom) {
      return Double.isFinite(x) && Double.isFinite(y) && width > 0
         && intersects(top, height, clipTop, clipBottom)
         && x >= left && x < (long)left + width
         && y >= Math.max(top, clipTop) && y < Math.min((long)top + height, clipBottom);
   }
}
