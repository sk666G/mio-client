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
import dev.schizo.client.settings.NamedEntry;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;

public class EnumOptionRow<E extends Enum<E> & NamedEntry> extends AbstractComponent {
   final EnumSettingComponent<E> enumComponent;
   final String label;
   final E value;
   final int selectableIndex;

   @Override
   public int getHeight() {
      return this.enumComponent
            .isUnavailable()
         ? 0
         : super.getHeight();
   }

   public EnumOptionRow(EnumSettingComponent<E> enumComponent, E value, String label, int yOffset, int selectableIndex) {
      super(enumComponent.getPanel(), yOffset);
      this.label = label;
      this.value = value;
      this.selectableIndex = selectableIndex;
      this.enumComponent = enumComponent;
   }

   void resetClippedHover() {
      this.hovered = false;
      this.hoverAnimation.setValue(0F);
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if(dev.schizo.client.utils.ExperimentalFeatures.isEnumConstantHidden(this.value)) return;
      super.render(poseStack, mouseX, mouseY);
      if (this.enumComponent.refinedRow()) {
         FontRenderer.INSTANCE.drawWithoutShadow(poseStack,
            StudioControlStyle.fitText(this.label, this.panel.getWidth() - 28),
            this.panel.getX() + 16, this.enumComponent.getY() + this.yOffset + this.getTextYOffset(),
            this.getUiModule().textColorSetting.getValue());
         return;
      }
      String fittedLabel = StudioControlStyle.fitText(this.label, this.panel.getWidth() - 8F);
      if (fittedLabel.isEmpty()) return;
      FontRenderer.INSTANCE
         .drawWithShadow(
            poseStack,
            fittedLabel,
            this.getPanel()
                  .getX()
               + this.getPanel()
                     .getWidth()
                  / 2.0F
               - StudioControlStyle.measureText(fittedLabel) / 2.0F,
            this.enumComponent
                     .getY()
                  + this.yOffset
               + this.getTextYOffset()
               - 1.0F
               - this.getHoverAnimationValue(),
            this.getUiModule().textColorSetting.getValue()
         );
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.enumComponent.isUnavailable()
         || !this.isMouseOver(mouseX, mouseY)
         || !this.enumComponent.isExpanded()) {
         return;
      }

      super.mouseClicked(mouseX, mouseY, button);
      if (this.enumComponent
            .getParentCloseState()
            .isOpen()
         && button == 0) {
         if(!dev.schizo.client.utils.ExperimentalFeatures.isEnumConstantHidden(this.value)) {
            this.enumComponent.getSetting().setValue(this.value);
            this.enumComponent.setSelectedIndex(this.selectableIndex);
         }
      }
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return this.enumComponent.isExpanded()
         && !dev.schizo.client.utils.ExperimentalFeatures.isEnumConstantHidden(this.value)
         && this.enumComponent.hitRow(mouseX, mouseY, this.yOffset);
   }
}
