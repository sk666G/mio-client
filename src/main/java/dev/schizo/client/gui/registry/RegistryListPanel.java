/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.registry;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.gui.panels.Panel;

class RegistryListPanel extends Panel {

   public RegistryListPanel(String title) {
      super(title);
   }

   void refreshRows() {
      for (var child : this.getRegistry()) {
         if (child instanceof RegistryEntryComponent<?> row) row.refreshVisibility();
      }
      this.updateLayout();
   }

   @Override
   public void init() {
      super.init();
      this.refreshRows();
   }

   @Override
   public void render(com.mojang.blaze3d.vertex.PoseStack pose, double mouseX, double mouseY) {
      this.refreshRows();
      super.render(pose, mouseX, mouseY);
   }

   @Override
   protected int getHeightLimit() {
      return ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight() / 2 + 10;
   }

}
