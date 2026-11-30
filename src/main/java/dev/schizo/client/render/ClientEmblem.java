package dev.schizo.client.render;

import java.util.Base64;
import net.minecraft.client.gui.GuiGraphics;

/** Monochrome mask sampled from the supplied square-and-compasses logo.
 * No external textures, font or shader resources are required during startup.
 */
public final class ClientEmblem {
   public static final int WIDTH = 96;
   public static final int HEIGHT = 101;
   public static final int RED = 0xFFFF0000;
   private static final byte[] MASK = Base64.getDecoder().decode(
      "AAAAAAAAAAAAAAAAAAAAAAAH4AAAAAAAAAAAAAAP8AAAAAAAAAAAAAA4GAAAAAAAAAAAAAAwDAAAAAAAAAAAAABgBgAAAAAAAAAAAABgBgAAAAAAAAAAAABgBgAAAAAAAAAAAABgBgAAAAAAAAAAAABgBgAAAAAAAAAAAABgBgAAAAAAAAAAAAAwDAAAAAAAAAAAAAA4HAAAAAAAAAAAAADeewAAAAAAAAAAAADn54AAAAAAAAAAAAHwD4AAAAAAAAAAAAH+f4AAAAAAAAAAAAP+f8AAAAAAAAAAAAP+P8AAAAAAAAAAAAP8P+AAAAAAAAAAAAf8H+AAAAAAAAAAAAf4H/AAAAAAAAAAAA/wD/AAAAAAAAAAAA/wD/gAAAAAAAAAAB/gB/gAAAAAAAAAAB/gA/wAAAAAAAAAAD/AA/wAAAAAAAAAAD/AAf4AAAAAAAAAAH+AAf4AAAAAAAAAAH8AAP8AAAAAAAAAAP8AAP8AAAAAAAAAAP4AAH+AAAAAAAAAAf4AAD+AAAAAAAAAAfgAAB+AAAAAAAAAA+AAAAfAAAAAAAAAA8AAAAPAAAAAAAAAA4AAAAHgAAAAAAAAB4AAAADgAAAAAAAABwAAAABwAAAAAAAADgAAAABwAAAAAAAADgAAAAA4AAAAAAAAHAAAAAA4AAAAAAAAHAAP4AAcAAAAAAAAOAB//EAcAAAAAAAAOAHwD8AOAAAAAAAAcAPgA8AOAAAAAAAAcAfAAcAHAAAAAYAA4A/AAMAHAAOAA8AA4A+AAMADAAfAB+ABwB+AAEADgA/gD/ABwB+AAAABgA/wH/gDgB8AAAABwD/4P/wDgD8AAAAAwH/8f/4DAD8AAAAA4P/8P/8HAD8AAAAAYf/8Hf+GAD8AP/gAc/+4D//OAD8AD+AAM//gB//MAD+AB8AAO//gA//cAB+AB8AAG/fAAd/YAB+AB8AAHfuAAH+4AA/AB8AAbf4AAH+2AA/AB8AA7v4AAD93AAfgB8AB5nwAABtvgAPwD4AD9lgAAAbvwAD4HgAH82AAAAbP4AA/+AAP8yAAAAHf8AAAAAAf+YAAAAG/+AAAAAA//YAAAAG//AAAAAB//MAAAAM//gAAAAD//sAAAAM//wAAAAH/vGAAAAYb/4AAAAP/2GAAAAYH/8AAAAf/4DAAAAwH/+AAAA/34DAAAAgD3/AAAB/7wAAAAAABv/gAAD/9gAAAAAAAf/wAAH/+AAAAAAAAf/4AAP/+AAAAAAAAP/8AAf+8AAAAAAAAG/+AA//YAAAAAAAAB//AB//gAAAAAAAAB//gD/fgAAAAAAAAA9/wH/vAAAAAAAAAAb/4P/2AAAAAAAAAAH/8f/4AAAAAAAAAAH/+//4AAAAAAAAAAD3//7wAAAAAAAAAABv//9gAAAAAAAAAAAf//+AAAAAAAAAAAAf/9+AAAAAAAAAAAAPf+8AAAAAAAAAAAAG//YAAAAAAAAAAAAB//gAAAAAAAAAAAAB//gAAAAAAAAAAAAA9vAAAAAAAAAAAAAAb2AAAAAAAAAAAAAAH4AAAAAAAAAAAAAAH4AAAAAAAAAAAAAADwAAAAAAAAAAAAAABgAAAAAAAAAAAAAAAAAAAAAAA");
   private ClientEmblem() {}

   static boolean ink(int x, int y) {
      return (MASK[y * (WIDTH / 8) + x / 8] & (128 >>> (x % 8))) != 0;
   }

   /** The same silhouette for custom HUD and menu rendering. */
   public static void draw(com.mojang.blaze3d.vertex.PoseStack poses, float left, float top, int height, int color) {
      if (height <= 0) return;
      int width = widthForHeight(height);
      for (int y = 0; y < height; y++) {
         int sy = Math.min(HEIGHT - 1, (int)((y + 0.5) * HEIGHT / height));
         for (int x = 0; x < width;) {
            int sx = Math.min(WIDTH - 1, (int)((x + 0.5) * WIDTH / width));
            if (!ink(sx, sy)) { x++; continue; }
            int start = x++;
            while (x < width && ink(Math.min(WIDTH - 1, (int)((x + 0.5) * WIDTH / width)), sy)) x++;
            GuiDrawUtils.fillRect(poses, left + start, top + y, left + x, top + y + 1, color);
         }
      }
   }

   public static void draw(GuiGraphics graphics, int left, int top, int height, int color) {
      if (height <= 0) return;
      int width = Math.max(1, Math.round(height * WIDTH / (float)HEIGHT));
      // Sample at the destination resolution, combining adjacent red pixels.
      for (int y = 0; y < height; y++) {
         int sy = Math.min(HEIGHT - 1, (int)((y + 0.5) * HEIGHT / height));
         for (int x = 0; x < width;) {
            int sx = Math.min(WIDTH - 1, (int)((x + 0.5) * WIDTH / width));
            if (!ink(sx, sy)) { x++; continue; }
            int start = x++;
            while (x < width && ink(Math.min(WIDTH - 1, (int)((x + 0.5) * WIDTH / width)), sy)) x++;
            graphics.fill(left + start, top + y, left + x, top + y + 1, color);
         }
      }
   }

   public static int widthForHeight(int height) {
      return Math.max(1, Math.round(height * WIDTH / (float)HEIGHT));
   }
}
