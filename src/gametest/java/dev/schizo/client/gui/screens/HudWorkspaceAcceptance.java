package dev.schizo.client.gui.screens;

import com.mojang.blaze3d.platform.Window;
import dev.schizo.client.render.GuiScaleUtils;

/** Actual panel bounds must fit above the tools overlay after layout settles. */
public final class HudWorkspaceAcceptance {
   private HudWorkspaceAcceptance() {}

   public static void verify(HudEditorScreen screen, Window window) {
      verifyAnchoredStacks(screen, window.getGuiScaledHeight());
      verifyMarginGestures(window);
      var toolbar = HudToolbar.layout(window.getGuiScaledWidth(), window.getGuiScaledHeight(), true);
      if (!toolbar.visible()) return;
      double scale = GuiScaleUtils.calculateScaleMultiplier(screen.getGuiScale());
      var panel = screen.getPanels().getFirst();
      if ((panel.getY() + panel.getHeight()) * scale > toolbar.y() - 3) {
         throw new IllegalStateException("HUD module panel overlaps toolbar: panel bottom="
            + (panel.getY() + panel.getHeight()) * scale + ", toolbar top=" + toolbar.y());
      }
   }

   private static void verifyMarginGestures(Window window) {
      int width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
      if (width < 40 || height < 20) return;
      var hud = dev.schizo.client.bootstrap.MixinModuleRegistry.gameHud;
      int originalX = hud.getSafeX(), originalY = hud.getSafeY();
      var controller = new HudMarginController();
      try {
         hud.setSafeX(8);
         double y = height / 2.0;
         if (!controller.mouseClicked(2, y, 0) || hud.getSafeX() != 8
            || !controller.mouseDragged(6, y, 0) || hud.getSafeX() != 12) {
            throw new IllegalStateException("HUD margin drag lost its initial grab offset");
         }
         controller.cancel();
         if (controller.active() || hud.getSafeX() != 8) {
            throw new IllegalStateException("HUD margin cancellation failed");
         }
         controller.mouseClicked(width - 2, y, 0);
         controller.mouseReleased(width - 5, y, 0);
         if (controller.active() || hud.getSafeX() != 11) {
            throw new IllegalStateException("HUD margin release did not apply final pointer position");
         }
         controller.mouseClicked(2, y, 0);
         controller.mouseDragged(5, y, 0);
         hud.setSafeX(4);
         controller.cancel();
         if (hud.getSafeX() != 4) {
            throw new IllegalStateException("HUD margin cancellation overwrote a newer setting");
         }
      } finally {
         controller.cancel();
         hud.setSafeX(originalX);
         hud.setSafeY(originalY);
      }
   }

   private static void verifyAnchoredStacks(HudEditorScreen screen, int viewportHeight) {
      for (var group : screen.getAnchorGroups()) {
         if (group.getAnchor() == dev.schizo.client.settings.options.HudAnchor.NONE) continue;
         boolean bottom = group.getAnchor().getVerticalAlignment() == dev.schizo.client.render.HudVerticalAlignment.BOTTOM;
         float total = 0F;
         for (Object element : group.getWidgets()) {
            var widget = (dev.schizo.client.render.HudWidgetRenderer)element;
            float height = widget.getDimensions()[1];
            if (Float.isFinite(height) && height > 0F) total += height;
         }
         if (total > viewportHeight || total <= 0F) continue;
         float edge = bottom ? viewportHeight : 0F;
         for (Object element : group.getWidgets()) {
            var widget = (dev.schizo.client.render.HudWidgetRenderer)element;
            float height = widget.getDimensions()[1];
            if (!Float.isFinite(height) || height <= 0F) continue;
            float y = widget.getY();
            if (y < -0.01F || y + height > viewportHeight + 0.01F
               || (bottom ? y + height > edge + 0.01F : y < edge - 0.01F)) {
               throw new IllegalStateException("Fitting HUD stack overlaps or escapes viewport: " + group.getAnchor());
            }
            edge = bottom ? y : y + height;
         }
      }
   }
}
