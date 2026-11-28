package dev.schizo.client.gui.screens;

import com.mojang.blaze3d.platform.Window;
import dev.schizo.client.render.GuiScaleUtils;

/** Actual panel bounds must fit above the tools overlay after layout settles. */
public final class HudWorkspaceAcceptance {
   private HudWorkspaceAcceptance() {}

   public static void verify(HudEditorScreen screen, Window window) {
      var toolbar = HudToolbar.layout(window.getGuiScaledWidth(), window.getGuiScaledHeight(), true);
      if (!toolbar.visible()) return;
      double scale = GuiScaleUtils.calculateScaleMultiplier(screen.getGuiScale());
      var panel = screen.getPanels().getFirst();
      if ((panel.getY() + panel.getHeight()) * scale > toolbar.y() - 3) {
         throw new IllegalStateException("HUD module panel overlaps toolbar: panel bottom="
            + (panel.getY() + panel.getHeight()) * scale + ", toolbar top=" + toolbar.y());
      }
   }
}
