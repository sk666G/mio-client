package dev.schizo.client.gui.screens;

import dev.schizo.client.render.HudGroupAlignment;

/** Shared draw/hit geometry and enable rules for the optional HUD tools overlay. */
final class HudToolbar {
   enum Action {
      GRID("Grid", null, 0), UNDO("Undo", null, 0), REDO("Redo", null, 0), CLEAR("Clear", null, 1),
      LEFT("Left", HudGroupAlignment.Mode.LEFT, 2), CENTER_X("Center X", HudGroupAlignment.Mode.CENTER_X, 2),
      RIGHT("Right", HudGroupAlignment.Mode.RIGHT, 2), TOP("Top", HudGroupAlignment.Mode.TOP, 2),
      CENTER_Y("Center Y", HudGroupAlignment.Mode.CENTER_Y, 2), BOTTOM("Bottom", HudGroupAlignment.Mode.BOTTOM, 2),
      DISTRIBUTE_X("Space X", HudGroupAlignment.Mode.DISTRIBUTE_X, 3), DISTRIBUTE_Y("Space Y", HudGroupAlignment.Mode.DISTRIBUTE_Y, 3),
      SCALE_DOWN("Size -", null, 1), SCALE_RESET("100%", null, 1), SCALE_UP("Size +", null, 1),
      POSITION("Properties", null, 1), BACKGROUND("", null, Integer.MAX_VALUE);

      final String label;
      final HudGroupAlignment.Mode mode;
      final int required;
      Action(String label, HudGroupAlignment.Mode mode, int required) {
         this.label = label;
         this.mode = mode;
         this.required = required;
      }
      String help() {
         return switch (this) {
            case GRID -> "Cycle the precision grid (G).";
            case UNDO -> "Undo the last HUD layout edit (Ctrl+Z).";
            case REDO -> "Redo the next HUD layout edit (Ctrl+Y).";
            case CLEAR -> "Clear the current widget selection.";
            case LEFT -> "Align selected left edges (Ctrl+Shift+Left).";
            case CENTER_X -> "Align horizontal centers (Ctrl+Shift+H).";
            case RIGHT -> "Align selected right edges (Ctrl+Shift+Right).";
            case TOP -> "Align selected top edges (Ctrl+Shift+Up).";
            case CENTER_Y -> "Align vertical centers (Ctrl+Shift+V).";
            case BOTTOM -> "Align selected bottom edges (Ctrl+Shift+Down).";
            case DISTRIBUTE_X -> "Distribute at least three widgets horizontally (Ctrl+Shift+X).";
            case DISTRIBUTE_Y -> "Distribute at least three widgets vertically (Ctrl+Shift+D).";
            case SCALE_DOWN -> "Decrease the selected widget scale by 1%; Shift: 10%.";
            case SCALE_RESET -> "Reset the selected widget scale to 100%.";
            case SCALE_UP -> "Increase the selected widget scale by 1%; Shift: 10%.";
            case POSITION -> "Inspect one widget and edit exact X/Y or supported scale.";
            case BACKGROUND -> "";
         };
      }
      boolean isScaleAction() { return this == SCALE_DOWN || this == SCALE_RESET || this == SCALE_UP; }
      boolean enabled(int selected, boolean undo, boolean redo) {
         return this != BACKGROUND && selected >= required && (this != POSITION || selected==1)
            && (this != UNDO || undo) && (this != REDO || redo);
      }
   }

   static final Action[] ACTIONS = java.util.Arrays.stream(Action.values()).filter(a -> a != Action.BACKGROUND).toArray(Action[]::new);
   private static final int PAD = 6, GAP = 3, BUTTON_HEIGHT = 18, HEADER = 19;

   record Cell(int x, int y, int width, int height) {
      boolean contains(double px, double py) {
         return px >= x && py >= y && px < x + width && py < y + height;
      }
   }

   record Layout(boolean visible, int x, int y, int width, int height, int columns, int cellWidth) {
      boolean contains(double px, double py) {
         return visible && px >= x && py >= y && px < (double)x + width && py < (double)y + height;
      }
      Cell cell(Action action) {
         int i = action.ordinal();
         return new Cell(x + PAD + i % columns * (cellWidth + GAP), y + HEADER + i / columns * (BUTTON_HEIGHT + GAP), cellWidth, BUTTON_HEIGHT);
      }
      Action hit(double px, double py) {
         if (!contains(px, py) || columns <= 0 || cellWidth <= 0) return null;
         double localX = px - x - PAD, localY = py - y - HEADER;
         if (localX < 0 || localY < 0) return null;
         int strideX = cellWidth + GAP, strideY = BUTTON_HEIGHT + GAP;
         int column = (int)(localX / strideX), row = (int)(localY / strideY);
         if (column >= columns || localX - (double)column * strideX >= cellWidth
            || localY - (double)row * strideY >= BUTTON_HEIGHT) return null;
         long index = (long)row * columns + column;
         return index < ACTIONS.length ? ACTIONS[(int)index] : null;
      }
   }

   static Layout layout(int viewportWidth, int viewportHeight, boolean requested) {
      if (!requested || viewportWidth < 180 || viewportHeight < 140) return new Layout(false, 0, 0, 0, 0, 1, 0);
      int available = Math.min(480, viewportWidth - 16);
      int columns = Math.max(2, Math.min(6, (available - 2 * PAD + GAP) / (56 + GAP)));
      int cellWidth = (available - 2 * PAD - (columns - 1) * GAP) / columns;
      int rows = (ACTIONS.length + columns - 1) / columns;
      int height = HEADER + rows * BUTTON_HEIGHT + (rows - 1) * GAP + PAD;
      int width = 2 * PAD + columns * cellWidth + (columns - 1) * GAP;
      if (height > viewportHeight / 2) return new Layout(false, 0, 0, 0, 0, 1, 0);
      return new Layout(true, (viewportWidth - width) / 2, viewportHeight - height - 8, width, height, columns, cellWidth);
   }

   /** Disabled controls retain a quiet cell surface rather than disappearing into the panel. */
   static int disabledSurface(StudioScreenTheme theme) {
      return StudioScreenTheme.blend(theme.panel(), theme.row(), 0.4);
   }

   /** Keep muted labels readable on the full range of supported dark workspace palettes. */
   static int disabledLabelColor(int surface) {
      int muted = 0xffb8b9c7;
      return StudioScreenTheme.contrast(muted, surface) >= 4.5 ? muted : 0xffdddddf;
   }

   /** Selection and scale take priority over optional keyboard hints in narrow windows. */
   static String headerTitle(int selected, Integer scalePercent, int available,
                             java.util.function.ToIntFunction<String> measure) {
      String status = selected + " selected" + (scalePercent == null ? "" : " | " + scalePercent + "%");
      String full = "HUD TOOLS | " + status;
      return measure.applyAsInt(full) <= available ? full : status;
   }

   /** The caller passes the measured width of the final displayed title. */
   static String headerHint(boolean keyboardFocused, int available, int titleWidth,
                            java.util.function.ToIntFunction<String> measure) {
      int remaining = Math.max(0, available - titleWidth - 8);
      String full = keyboardFocused ? "Enter: run | Esc: leave" : "F6: tools | T: hide";
      if (measure.applyAsInt(full) <= remaining) return full;
      String compact = keyboardFocused ? "Enter / Esc" : "F6 / T";
      return measure.applyAsInt(compact) <= remaining ? compact : "";
   }

   /** Panel coordinates use Schizo's scaled space; the toolbar uses vanilla GUI space. */
   static int panelWorkspaceHeight(Layout layout, int viewportHeight, double panelScale) {
      if (!Double.isFinite(panelScale) || panelScale <= 0) return 0;
      int bottom = layout.visible() ? Math.max(0, layout.y() - 4) : Math.max(0, viewportHeight);
      return (int)Math.floor(bottom / panelScale);
   }

   /** Circular keyboard traversal; disabled actions are never focused. */
   static int nextEnabled(int current, int direction, int count, java.util.function.IntPredicate enabled) {
      if (count <= 0) return -1;
      int step = direction < 0 ? -1 : 1;
      int index = current >= 0 && current < count ? current : step > 0 ? count-1 : 0;
      for(int visited=0; visited<count; visited++) {
         index = Math.floorMod(index+step,count);
         if(enabled.test(index)) return index;
      }
      return -1;
   }

   /** Move by visual rows, keeping the column when possible and skipping disabled cells. */
   static int nextEnabledRow(int current, int direction, int count, int columns,
                             java.util.function.IntPredicate enabled) {
      if (count <= 0 || columns <= 0) return -1;
      if (current < 0 || current >= count) return nextEnabled(current, direction, count, enabled);
      int rows = 1 + (count - 1) / columns;
      int row = current / columns, column = current % columns;
      int step = direction < 0 ? -1 : 1;
      for (int visited = 1; visited < rows; visited++) {
         int targetRow = Math.floorMod(row + step * visited, rows);
         int start = targetRow * columns;
         int length = Math.min(columns, count - start);
         int best = -1, distance = Integer.MAX_VALUE;
         for (int c = 0; c < length; c++) {
            int candidate = start + c;
            int offset = Math.abs(c - column);
            if (offset < distance && enabled.test(candidate)) {
               best = candidate;
               distance = offset;
            }
         }
         if (best >= 0) return best;
      }
      return enabled.test(current) ? current : nextEnabled(current, direction, count, enabled);
   }

   private HudToolbar() {}
}
