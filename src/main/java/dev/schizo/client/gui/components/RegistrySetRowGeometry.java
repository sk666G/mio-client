package dev.schizo.client.gui.components;

/** Reserve space only for a count that actually fits inside the row. */
final class RegistrySetRowGeometry {
   private RegistrySetRowGeometry() {}

   static boolean showCount(float width, float countWidth) {
      return Float.isFinite(width) && Float.isFinite(countWidth)
         && countWidth > 0F && countWidth <= width - 13F;
   }

   static float labelWidth(float width, float countWidth) {
      if (!Float.isFinite(width)) return 0F;
      return Math.max(0F, width - (showCount(width, countWidth) ? countWidth + 19F : 13F));
   }
}
