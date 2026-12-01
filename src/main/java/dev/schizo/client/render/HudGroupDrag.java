package dev.schizo.client.render;

import java.util.List;

/** Relative drag geometry. Grid mode snaps the shared displacement, never each member separately. */
public final class HudGroupDrag {
   private HudGroupDrag() {}

   /** Null indicates invalid geometry; caller should cancel the gesture. */
   public static HudGroupMove.Delta plan(List<HudGroupMove.Bounds> bounds, float width, float height,
                                         double dx, double dy, int gridStep) {
      if (bounds.size() < 2 || !Float.isFinite(width) || !Float.isFinite(height) || width <= 0 || height <= 0
         || !Double.isFinite(dx) || !Double.isFinite(dy)) return null;
      for (var b : bounds) {
         if (!Float.isFinite(b.x()) || !Float.isFinite(b.y()) || !Float.isFinite(b.width()) || !Float.isFinite(b.height())
            || b.width() < 0 || b.height() < 0 || b.x() < 0 || b.y() < 0
            || b.x() + b.width() > width + 0.001F || b.y() + b.height() > height + 0.001F) return null;
      }
      if (!HudWidgetDrag.hasMoved(0D, 0D, dx, dy)) return new HudGroupMove.Delta(0, 0);
      if (gridStep > 0) {
         dx = snapDisplacement(dx, gridStep);
         dy = snapDisplacement(dy, gridStep);
      }
      float x = (float)Math.max(-width, Math.min(width, dx));
      float y = (float)Math.max(-height, Math.min(height, dy));
      return HudGroupMove.clamp(bounds, width, height, x, y);
   }

   /** Round relative half-steps away from zero in either drag direction. */
   private static double snapDisplacement(double displacement, int gridStep) {
      return Math.copySign(Math.floor(Math.abs(displacement) / gridStep + 0.5D) * gridStep, displacement);
   }

   /** Accept a candidate snap independently on each axis, without distorting group spacing. */
   public static HudGroupMove.Delta acceptSnap(List<HudGroupMove.Bounds> bounds, float width, float height,
                                               HudGroupMove.Delta original, HudGroupMove.Delta candidate) {
      var horizontal = new HudGroupMove.Delta(candidate.x(), original.y());
      float x = HudGroupMove.fits(bounds, width, height, horizontal) ? candidate.x() : original.x();
      var vertical = new HudGroupMove.Delta(x, candidate.y());
      return HudGroupMove.fits(bounds, width, height, vertical)
         ? vertical : new HudGroupMove.Delta(x, original.y());
   }
}
