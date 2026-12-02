package dev.schizo.client.render;

import net.minecraft.client.gui.GuiGraphics;

/** Minimal loading screen: opaque black and the supplied emblem tinted red only. */
public final class LoadingOverlayRenderer {
   public static final int BACKGROUND = 0xFF000000;
   public static final int EMBLEM_TINT = 0xFFFF0000;
   private LoadingOverlayRenderer() {}

   // Retain the established call signature; startup appearance is intentionally static.
   public static void render(GuiGraphics graphics, float opacity, float backgroundOpacity, float logoScale,
                             boolean textReady) {
      int width = graphics.guiWidth(), height = graphics.guiHeight();
      if (width <= 0 || height <= 0) return;
      graphics.fill(0, 0, width, height, BACKGROUND);
      int size = emblemHeight(width, height);
      ClientEmblem.drawTinted(graphics, (width - ClientEmblem.widthForHeight(size)) / 2,
         (height - size) / 2, size, EMBLEM_TINT);
   }

   static int emblemHeight(int width, int height) {
      return Math.max(1, Math.min(160, Math.min(width / 3, height / 3)));
   }
}
