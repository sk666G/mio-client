package dev.schizo.client.gui.screens;

/** Exclusive pointer ownership for the two HUD safe-margin axes. */
final class HudMarginDrag {
   enum Axis { NONE, HORIZONTAL, VERTICAL }

   private Axis axis = Axis.NONE;
   private boolean farEdge;

   /** Immutable grab geometry. Movement is relative to the initial margin,
    * not the absolute cursor position inside the margin's hit area. */
   record Gesture(double pointer, int extent, int initial, boolean farEdge) {
      boolean valid() {
         return Double.isFinite(pointer) && extent > 0 && initial >= 0;
      }

      int valueAt(double nextPointer, int maximum) {
         if (!valid() || !Double.isFinite(nextPointer) || maximum < 0) return initial;
         double delta = nextPointer - pointer;
         double requested = initial + (farEdge ? -delta : delta);
         if (!Double.isFinite(requested)) return initial;
         return (int)Math.round(Math.max(0D, Math.min(maximum, requested)));
      }
   }

   boolean active() { return this.axis != Axis.NONE; }

   Gesture grab(double pointer, int extent, int initial) {
      if (!this.active()) throw new IllegalStateException("No HUD margin owns the pointer");
      return new Gesture(pointer, extent, initial, this.farEdge);
   }

   void press(boolean horizontalHit, boolean verticalHit, boolean rightHalf, boolean bottomHalf) {
      this.axis = horizontalHit ? Axis.HORIZONTAL : verticalHit ? Axis.VERTICAL : Axis.NONE;
      this.farEdge = this.axis == Axis.HORIZONTAL ? rightHalf : this.axis == Axis.VERTICAL && bottomHalf;
   }

   boolean horizontal() { return this.axis == Axis.HORIZONTAL; }
   boolean vertical() { return this.axis == Axis.VERTICAL; }

   int distance(int pointer, int extent) {
      return this.farEdge ? Math.abs(pointer - extent) : pointer;
   }

   void release() {
      this.axis = Axis.NONE;
      this.farEdge = false;
   }
}
