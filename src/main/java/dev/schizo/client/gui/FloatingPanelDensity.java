package dev.schizo.client.gui;

/** Density is independent of visual style; compact rows never shrink the font. */
public final class FloatingPanelDensity {
   private FloatingPanelDensity() {}

   public static int headerHeight(int standard, int fontHeight, boolean compact) {
      return compact ? Math.min(standard, Math.max(Math.max(1, fontHeight) + 5, standard - 4)) : standard;
   }

   public static int rowHeight(int standardPadding, int fontHeight, boolean compact) {
      return fontHeight + (compact ? Math.min(standardPadding, Math.max(3, standardPadding - 3)) : standardPadding);
   }
}
