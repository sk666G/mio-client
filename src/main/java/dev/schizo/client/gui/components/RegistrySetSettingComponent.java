/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;

import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.registry.RegistrySetScreen;
import dev.schizo.client.settings.RegistrySetSetting;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.Set;

public class RegistrySetSettingComponent<E> extends SettingComponent<java.util.Set<E>> implements KeyboardSettingControl {

   private final RegistrySetSetting<E> registrySetting;

   public RegistrySetSettingComponent(Panel panel, ModuleComponent moduleComponent, RegistrySetSetting<E> setting) {
      super(panel, moduleComponent, setting);
      this.registrySetting = setting;
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (!this.isUnavailable()) {
         float x = this.panel.getX(), y = this.panel.getY() + this.yOffset;
         float w = this.panel.getWidth(), h = this.getHeight();
         String name = this.setting.getName();
         String count = "[" + this.setting.getValue().size() + "]";
         float countWidth = StudioControlStyle.measureTextOrNaN(count);
         boolean showCount = RegistrySetRowGeometry.showCount(w, countWidth);
         String label = StudioControlStyle.fitText(name, RegistrySetRowGeometry.labelWidth(w, countWidth));
         this.renderWithLabelTooltip(poseStack, mouseX, mouseY,
            !showCount || !name.equals(label) ? name + " " + count : null);
         Color accent = this.getUiModule().colorSetting.getValue();
         FontRenderer font = FontRenderer.INSTANCE;
         StudioControlStyle.softRect(poseStack, x + 3, y + 1, w - 6, h - 2, 0x0CFFFFFF);
         if (!label.isEmpty()) {
            font.drawWithoutShadow(poseStack, label, x + 6, y + this.getTextYOffset(),
               this.getUiModule().textColorSetting.getValue());
         }
         if (showCount) {
            font.drawWithoutShadow(poseStack, count, x + w - 7 - countWidth, y + this.getTextYOffset(), accent);
         }
      }
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (!this.isUnavailable()) {
         super.mouseClicked(mouseX, mouseY, button);
         if (this.isMouseOver(mouseX, mouseY) && (button == 0 || button == 1)) {
            new RegistrySetScreen<>(
                  ClientAccess.schizoMinecraft.screen,
                  this.registrySetting
               )
               .open();
         }
      }
   }


   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (action != KeyboardSettingControl.Action.ACTIVATE || this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      new RegistrySetScreen<>(ClientAccess.schizoMinecraft.screen, this.registrySetting).open();
      return true;
   }
}
