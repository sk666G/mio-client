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
   private final HudTextWidthCache sortWidthCache = new HudTextWidthCache();
   private String sortLabel = "";
   private float sortWidth;

   void refreshSortKey(boolean byLength, dev.schizo.client.render.FontRenderer font, Object fontIdentity) {
      this.sortLabel = this.module.getInfoString();
      if (byLength) this.sortWidth = this.sortWidthCache.measure(this.sortLabel, fontIdentity, font::getWidth);
      else this.sortWidthCache.clear();
   }

   String sortLabel() { return this.sortLabel; }
   float sortWidth() { return this.sortWidth; }

   public ModuleListHudRow(ModuleListModule owner, Module module) {
      super(() -> {
         String infoText = module.getInfoString();
         return Component.literal(infoText);
      }, () -> {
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
