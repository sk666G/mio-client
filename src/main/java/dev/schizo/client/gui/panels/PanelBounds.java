package dev.schizo.client.gui.panels;

final class PanelBounds {
   private PanelBounds() {
   }

   static int clampPosition(int coordinate, double viewportSize, int panelSize) {
      int limit = (int)Math.max(0, viewportSize - panelSize);
      return Math.clamp(coordinate, 0, limit);
   }

   /** Inclusive header edges, matching the existing pointer routing. */
   static boolean containsHeader(int x, int y, int width, int height, double mouseX, double mouseY) {
      return mouseX >= x && mouseX <= x + (double)width
         && mouseY >= y && mouseY <= y + (double)height;
   }

   /** Floating category chrome owns only its drawn half-open rectangle. */
   static boolean containsFloatingArea(int x, int y, int width, int height, double mouseX, double mouseY) {
      return width > 0 && height > 0 && Double.isFinite(mouseX) && Double.isFinite(mouseY)
         && mouseX >= x && mouseX < x + (double)width
         && mouseY >= y && mouseY < y + (double)height;
   }

   static int visibleHeight(int headerHeight, int totalHeight, float expansion) {
      int body = Math.max(0, totalHeight - headerHeight);
      float progress = Float.isFinite(expansion) ? Math.clamp(expansion, 0.0F, 1.0F) : 0.0F;
      return headerHeight + (int)(body * progress);
   }

   /** Sample once per header so its surface, accents and text share one animation phase. */
   static float headerAlphaFactor(float progress) {
      return (Float.isFinite(progress) ? Math.clamp(progress, 0F, 1F) : 0F) * 0.5F + 0.5F;
   }

   /**
    * Keep floating category text legible while the background dims.
    * The original hover animation still controls the remaining contrast.
    */
   static float floatingHeaderForeground(float surfaceFactor) {
      float factor = Float.isFinite(surfaceFactor) ? Math.clamp(surfaceFactor, 0.5F, 1F) : 0.5F;
      return 0.85F + 0.15F * ((factor - 0.5F) * 2F);
   }

   /** Preserve the original float arithmetic and 8-bit rounding. */
   static int headerAlpha(int sourceAlpha, float factor) {
      return Math.round(sourceAlpha / 255.0F * factor * 255.0F);
   }

   /** Match the existing 8-bit alpha truncation and skip entirely transparent fades. */
   static int scrollFadeAlpha(float amount, float expansion, int visibleContent) {
      if (visibleContent <= 0 || !Float.isFinite(amount) || !Float.isFinite(expansion)) return 0;
      float fade = Math.clamp(amount, 0F, 1F);
      if (expansion < 1F) fade *= Math.max(0F, expansion);
      return (int)(0.3F * fade * 255F);
   }

   /** Skip the overlay matrix scope when neither fade nor outline submits geometry. */
   static boolean hasOverlay(int bottomAlpha, int topAlpha, boolean outline) {
      return outline || bottomAlpha > 0 || topAlpha > 0;
   }

   static int viewportHeight(int contentHeight, int limit, boolean unlimited) {
      return unlimited ? contentHeight : Math.min(contentHeight, limit);
   }

   static double clampScroll(double offset, int contentHeight, int viewportHeight) {
      if (!Double.isFinite(offset)) return 0.0;
      return Math.clamp(offset, Math.min(0.0, (double)viewportHeight - contentHeight), 0.0);
   }

   /** Row positions use truncation toward zero, including fractional negative scroll. */
   static int scrollPixelDelta(float previous, float next) {
      return (int)next - (int)previous;
   }

   static double scrollBy(double offset, double wheel, int contentHeight, int viewportHeight) {
      if (!Double.isFinite(wheel)) return clampScroll(offset, contentHeight, viewportHeight);
      // Bound the wheel before multiplication, retaining fractional trackpad steps.
      double delta = Math.clamp(wheel, -1_000_000.0, 1_000_000.0) * 20.0;
      return clampScroll(clampScroll(offset, contentHeight, viewportHeight) + delta, contentHeight, viewportHeight);
   }

   static double revealRow(double current, int rowTop, int rowHeight, int headerHeight, int contentHeight, int viewportHeight) {
      int body = Math.max(0, viewportHeight - headerHeight);
      if (body == 0 || rowHeight <= 0) return clampScroll(current, contentHeight, viewportHeight);
      double offset = clampScroll(current, contentHeight, viewportHeight);
      // Row drawing uses the truncated pixel offset, not the fractional animation sample.
      int pixelOffset = (int)offset;
      if ((long)rowTop + pixelOffset < headerHeight || rowHeight > body) offset = headerHeight - (double)rowTop;
      else if ((long)rowTop + rowHeight + pixelOffset > viewportHeight) offset = viewportHeight - (double)rowTop - rowHeight;
      return clampScroll(offset, contentHeight, viewportHeight);
   }

   static int ensureHeaderVisible(int computedLimit, int headerHeight) {
      return Math.max(computedLimit, Math.max(1, headerHeight + 1));
   }
}
