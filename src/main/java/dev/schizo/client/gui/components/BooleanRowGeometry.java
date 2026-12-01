package dev.schizo.client.gui.components;

/** Layout and action routing shared by the refined boolean rows. */
final class BooleanRowGeometry {
   static final float LEFT = 6;
   static final float RIGHT = 6;
   static final float TOGGLE_WIDTH = 25;
   static final float EXPANSION_WIDTH = 14;
   static final float GAP = 4;
   enum Action { NONE, TOGGLE, EXPAND }
   private BooleanRowGeometry() {}

   static float expansionLeft(float width) { return width - RIGHT - EXPANSION_WIDTH; }

   static float toggleLeft(float width, boolean dependency) {
      return width - RIGHT - TOGGLE_WIDTH - (dependency ? EXPANSION_WIDTH + GAP : 0);
   }

   static float labelWidth(float width, boolean group, boolean dependency) {
      float limit = group ? expansionLeft(width) : toggleLeft(width, dependency);
      return Math.max(0, limit - LEFT - GAP);
   }

   /** Animate from the actual left inset, retaining the existing enabled right edge. */
   static float legacyFillWidth(float width, float padding, float progress) {
      if (!Float.isFinite(width) || !Float.isFinite(padding) || padding < 0F) return 0F;
      return Math.max(0F, width - padding - 1F) * StudioControlGeometry.clampProgress(progress);
   }

   /** The visible portion of a row is the only pointer target, including shared edges. */
   static boolean hitRow(double x, double y, int left, int width, int top, int height, int clipTop, int clipBottom) {
      return dev.schizo.client.gui.AnimatedRowClip.contains(x, y, left, width, top, height, clipTop, clipBottom);
   }

   static Action action(int button, boolean group, boolean dependency, boolean refined, double localX, float width) {
      if (!Float.isFinite(width) || width <= 0 || !Double.isFinite(localX) || localX < 0 || localX >= width) return Action.NONE;
      if (button == 1) return dependency || group ? Action.EXPAND : Action.NONE;
      if (button != 0) return Action.NONE;
      if (group) return refined ? Action.EXPAND : Action.NONE;
      if (refined && dependency && localX >= expansionLeft(width)) return Action.EXPAND;
      return Action.TOGGLE;
   }
}
