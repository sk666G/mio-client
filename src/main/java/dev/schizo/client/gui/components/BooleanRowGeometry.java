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

   static Action action(int button, boolean group, boolean dependency, boolean refined, double localX, float width) {
      if (!Double.isFinite(localX) || localX < 0 || localX >= width) return Action.NONE;
      if (button == 1) return dependency || group ? Action.EXPAND : Action.NONE;
      if (button != 0) return Action.NONE;
      if (group) return refined ? Action.EXPAND : Action.NONE;
      if (refined && dependency && localX >= expansionLeft(width)) return Action.EXPAND;
      return Action.TOGGLE;
   }
}
