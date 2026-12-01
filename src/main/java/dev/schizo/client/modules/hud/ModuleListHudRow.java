/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.modules.Module;

import net.minecraft.network.chat.Component;

public class ModuleListHudRow extends HudTextRow {
   private final Module module;
   private String sortLabel = "";

   void refreshSortKey(boolean byLength, dev.schizo.client.render.FontRenderer font, Object fontIdentity) {
      this.sortLabel = this.module.getInfoString();
      if (byLength) this.refreshSortWidth(this.sortLabel, font, fontIdentity);
   }

   String sortLabel() { return this.sortLabel; }

   public ModuleListHudRow(ModuleListModule owner, Module module) {
      super(HudListWork.reuseLabel(module::getInfoString, Component::literal), () -> {
         return module.isToggled()
            && module.isDrawn()
            && (!module.getKeybind().isUnbound()
               || !owner.onlyBoundSetting.getValue());
      });
      this.module = module;
   }

   public Module getModule() {
      return this.module;
   }

}
