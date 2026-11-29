/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.gui.panels.ModuleCategoryPanel;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.modules.ModuleCategory;

public class HudModulePanel extends ModuleCategoryPanel {
   private int workspaceHeight = Integer.MAX_VALUE;

   public void setWorkspaceHeight(int height) {
      int next = Math.max(0, height);
      if (this.workspaceHeight == next) return;
      this.workspaceHeight = next;
      this.updateLayout();
   }

   @Override
   public void placeWithinViewport(int x, int y, double width, double height) {
      super.placeWithinViewport(x, y, width, Math.min(height, this.workspaceHeight));
   }

   @Override
   protected int getHeightLimit() {
      int height = 0;

      for (Object childElement : this.children) {
         GuiElement child = (GuiElement)childElement;
         height += child.getBaseHeight() + 1;
      }

      return Math.max(this.getHeaderHeight() + 1, Math.min(height, this.workspaceHeight));
   }

   public HudModulePanel() {
      super(ModuleCategory.HUD);
   }

}
