package dev.schizo.client.modules.hud;

/** Fixed-size local geometry; independent of graphics and Minecraft input. */
final class KeystrokesGeometry {
   static final int WIDTH = 70;
   static final int CELL = 22;
   static final int GAP = 2;
   private KeystrokesGeometry() {}

   static boolean visible(int key, boolean jump, boolean mouse) {
      return key >= 0 && (key < 4 || key == 4 && jump || key >= 5 && key < 7 && mouse);
   }

   static int height(boolean jump, boolean mouse) {
      return CELL * 2 + GAP + (jump ? CELL + GAP : 0) + (mouse ? CELL + GAP : 0);
   }

   static int x(int key) {
      return switch (key) {
         case 0, 2 -> CELL + GAP;
         case 3 -> (CELL + GAP) * 2;
         case 6 -> (WIDTH + GAP) / 2;
         default -> 0;
      };
   }

   static int y(int key, boolean jump) {
      return switch (key) {
         case 0 -> 0;
         case 1, 2, 3 -> CELL + GAP;
         case 4 -> (CELL + GAP) * 2;
         default -> (CELL + GAP) * (jump ? 3 : 2);
      };
   }

   static int width(int key) {
      return key == 4 ? WIDTH : key >= 5 ? (WIDTH - GAP) / 2 : CELL;
   }
}
