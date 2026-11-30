package dev.schizo.client.gui;

/** Half-open row clipping shared by animated body drawing and new pointer presses. */
public final class AnimatedRowClip {
   private AnimatedRowClip() {}

   public static boolean intersects(int top, int height, int clipTop, int clipBottom) {
      return height > 0 && clipBottom > clipTop
         && top < clipBottom && (long)top + height > clipTop;
   }

   public static boolean contains(double x, double y, int left, int width,
                                  int top, int height, int clipTop, int clipBottom) {
      return Double.isFinite(x) && Double.isFinite(y) && width > 0
         && intersects(top, height, clipTop, clipBottom)
         && x >= left && x < (long)left + width
         && y >= Math.max(top, clipTop) && y < Math.min((long)top + height, clipBottom);
   }
}
