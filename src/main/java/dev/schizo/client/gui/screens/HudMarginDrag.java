package dev.schizo.client.gui.screens;

/** Exclusive pointer ownership for the two HUD safe-margin axes. */
final class HudMarginDrag {
   enum Axis { NONE, HORIZONTAL, VERTICAL }

   private Axis axis = Axis.NONE;
   private boolean farEdge;

   void press(boolean horizontalHit, boolean verticalHit, boolean rightHalf, boolean bottomHalf) {
      this.axis = horizontalHit ? Axis.HORIZONTAL : verticalHit ? Axis.VERTICAL : Axis.NONE;
      this.farEdge = this.axis == Axis.HORIZONTAL ? rightHalf : this.axis == Axis.VERTICAL && bottomHalf;
   }

   boolean horizontal() { return this.axis == Axis.HORIZONTAL; }
   boolean vertical() { return this.axis == Axis.VERTICAL; }

   double distance(double pointer, int extent) {
      return this.farEdge ? Math.abs(pointer - extent) : pointer;
   }

   void release() {
      this.axis = Axis.NONE;
      this.farEdge = false;
   }
}
