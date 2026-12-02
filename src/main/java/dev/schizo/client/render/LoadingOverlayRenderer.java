package dev.schizo.client.render;

import net.minecraft.client.gui.GuiGraphics;

/** Black loading screen with supplied red raster and pink resource-reload progress. */
public final class LoadingOverlayRenderer {
   public static final int BACKGROUND = 0xFF000000;
   public static final int EMBLEM_TINT = 0xFFFF0000;
   public static final int BAR_COLOR = 0xFFFF66C4;
   public static final int BAR_RAIL = 0xFF21121B;
   private LoadingOverlayRenderer() {}

   // Retain the established call signature; startup appearance is intentionally static.
   public static void render(GuiGraphics graphics, float opacity, float backgroundOpacity, float logoScale,
                             boolean textReady) {
      int width = graphics.guiWidth(), height = graphics.guiHeight();
      if (width <= 0 || height <= 0) return;
      graphics.fill(0, 0, width, height, BACKGROUND);
      int size = emblemHeight(width, height);
      ClientEmblem.drawLoading(graphics, (width - ClientEmblem.widthForHeight(size)) / 2,
         (height - size) / 2, size, EMBLEM_TINT);
   }

   /** Reuse the vanilla bar geometry and actual smoothed reload progress. */
   public static void renderProgress(GuiGraphics graphics, int left, int top, int right, int bottom,
                                     float progress, float opacity) {
      left = Math.max(0, left);
      top = Math.max(0, top);
      right = Math.min(graphics.guiWidth(), right);
      bottom = Math.min(graphics.guiHeight(), bottom);
      int width = right - left, height = bottom - top;
      if (width < 3 || height < 3 || LoadingMotion.unit(opacity) == 0) return;

      int pink = withOpacity(BAR_COLOR, opacity);
      graphics.fill(left, top, right, bottom, pink);
      graphics.fill(left + 1, top + 1, right - 1, bottom - 1, BACKGROUND);
      if (width < 5 || height < 5) return;
      graphics.fill(left + 2, top + 2, right - 2, bottom - 2, withOpacity(BAR_RAIL, opacity));
      int fill = LoadingMotion.progressWidth(width - 4, progress);
      if (fill > 0) graphics.fill(left + 2, top + 2, left + 2 + fill, bottom - 2, pink);
   }

   static int withOpacity(int argb, float opacity) {
      return (argb & 0x00FFFFFF) | (Math.round((argb >>> 24) * LoadingMotion.unit(opacity)) << 24);
   }

   static int emblemHeight(int width, int height) {
      return Math.max(1, Math.min(160, Math.min(width / 3, height / 3)));
   }
}
