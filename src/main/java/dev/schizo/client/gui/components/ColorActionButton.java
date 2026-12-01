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

import dev.schizo.client.gui.components.AbstractComponent;
import dev.schizo.client.gui.components.ColorSettingComponent;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;

public abstract class ColorActionButton extends AbstractComponent {
   protected final ColorSettingComponent editor;
   protected final String label;
   protected Runnable action;
   private final boolean rightHalf;

   public abstract float getLabelOffsetX();

   public String getName() {
      return this.label;
   }

   public ColorActionButton(int yOffset, ColorSettingComponent editor, String label, boolean rightHalf, Runnable action) {
      super(editor.getPanel(), yOffset);
      this.rightHalf = rightHalf;
      this.editor = editor;
      this.label = label;
      this.action = action;
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.editor.isUnavailable()) {
         return;
      }

      super.render(poseStack, mouseX, mouseY);
      FontRenderer.INSTANCE
         .drawWithShadow(
            poseStack,
            this.getName(),
            this.panel
                  .getX()
               + this.getLabelOffsetX(),
            this.panel
                     .getY()
                  + this.yOffset
               + 0.0F
               + this.getTextYOffset()
               - this.getHoverAnimationValue(),
            this.getUiModule().textColorSetting.getValue()
         );
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.editor.isUnavailable()) {
         return;
      }

      super.mouseClicked(mouseX, mouseY, button);
      if (this.isMouseOver(mouseX, mouseY) && button == 0) {
         this.action.run();
      }
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return this.editor.acceptsControlPointer(mouseX, mouseY)
         && ColorPickerInput.actionHit(mouseX, mouseY, this.panel.getX(),
            this.panel.getY() + this.yOffset, this.panel.getWidth(), this.getHeight(), this.rightHalf);
   }

}
