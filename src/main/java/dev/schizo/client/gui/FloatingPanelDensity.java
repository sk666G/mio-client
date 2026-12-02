package dev.schizo.client.gui;

/** Density is independent of visual style; compact rows never shrink the font. */
public final class FloatingPanelDensity {
   private FloatingPanelDensity() {}

   public static int headerHeight(int standard, int fontHeight, boolean compact) {
      int font = Math.max(1, fontHeight);
      int preferred = compact ? Math.min(standard, Math.max(font + 5, standard - 4)) : standard;
      // Preserve the usual style dimensions, but never let a larger font escape its header.
      return Math.max(preferred, font + 2);
   }

   public static int rowHeight(int standardPadding, int fontHeight, boolean compact) {
      return fontHeight + (compact ? Math.min(standardPadding, Math.max(3, standardPadding - 3)) : standardPadding);
   }
}
