/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.gui.components.ComponentFlag;
import dev.schizo.client.gui.CursorType;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.audio.SoundClip;
import dev.schizo.client.utils.collections.NamedIdentifier;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.modules.PermanentModule;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;

public abstract class AbstractComponent implements ClientAccess, GuiElement {
   protected final FloatAnimation hoverAnimation = new FloatAnimation();
   protected final Panel panel;
   protected int yOffset;
   protected int flags;
   protected boolean hovered = false;

   @Override
   public int getYOffset() {
      return this.yOffset;
   }

   @Override
   public void setYOffset(int yOffset) {
      this.yOffset = yOffset;
   }

   protected boolean isLeftClickEligible() {
      return !(this instanceof ModuleComponent component)
         || !(component.getModule() instanceof PermanentModule);
   }

   protected int getHorizontalPadding() {
      return this.hasFlag(ComponentFlag.PADDING_SHIFT) ? 2 : 1;
   }

   public Panel getPanel() {
      return this.panel;
   }

   protected float getHoverAnimationValue() {
      return this.hoverAnimation.getValue();
   }

   protected float clampYToPanel(float yCoordinate) {
      return Mth.clamp(
         yCoordinate,
         this.panel.getY() + this.panel.getHeaderHeight() - 2,
         this.panel.getY() + this.panel.getHeight()
      );
   }

   public AbstractComponent(Panel panel) {
      this(panel, 0);
   }

   public AbstractComponent(Panel panel, int yOffset) {
      this.panel = panel;
      this.yOffset = yOffset;
   }

   public boolean hasFlag(ComponentFlag flag) {
      return (this.flags & flag.getMask()) == flag.getMask();
   }

   public void addFlags(ComponentFlag... flagsToAdd) {
      for (ComponentFlag flag : flagsToAdd) {
         this.flags |= flag.getMask();
      }
   }

   @Override
   public void render(PoseStack stack, double mouseX, double mouseY) {
      this.renderWithHover(stack, mouseX, mouseY, this.isMouseOver(mouseX, mouseY));
   }

   /** Reuse one pointer sample for sound, cursor and hover animation within this draw. */
   protected final void renderWithHover(PoseStack stack, double mouseX, double mouseY, boolean mouseOver) {
      if (mouseOver) {
         if (!this.hovered
            && this.getUiModule().hoverSetting.getValue()
            && !this.hasFlag(ComponentFlag.SILENT)
            && !this.hasFlag(ComponentFlag.SILENT_HOVER)) {
            SoundClip hoverSound = ClientContext.soundManager
               .getSound(
                  this.getUiModule()
                     .hoverSoundSetting
                     .getValue()
               );
            if (hoverSound != null) {
               hoverSound.play(
                  this.getUiModule()
                     .hoverVolumeSetting
                     .getValue()
               );
            }
         }

         this.hovered = true;
         ClientContext.getClickGui()
            .markHovered();
         ClientScreen.cursor = CursorType.POINTER;
      } else {
         this.hovered = false;
      }

      if (this.hoverAnimation.needsTimedTarget(mouseOver)) {
         this.hoverAnimation.setTarget(mouseOver, dev.schizo.client.gui.UiMotionPolicy.durationMillis(
            65L, this.getUiModule().getAnimationSpeed()));
      }
      GuiElement.super.render(stack, mouseX, mouseY);
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return mouseX
            > this.panel
               .getX()
         && mouseX
            < this.panel
                  .getX()
               + this.panel
                  .getWidth()
         && mouseY
            > this.clampYToPanel(
               this.panel
                     .getY()
                  + this.yOffset
            )
         && mouseY
            < this.clampYToPanel(
               this.panel
                     .getY()
                  + this.getHeight()
                  + this.yOffset
            );
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isMouseOver(mouseX, mouseY)
         && !this.hasFlag(ComponentFlag.SILENT)) {
         if (button == 0 && this.isLeftClickEligible()) {
            if (this.getUiModule()
               .leftClickSetting
               .getValue()) {
               SoundClip leftClickSound = ClientContext.soundManager
                  .getSound(
                     this.getUiModule()
                        .leftClickSoundSetting
                        .getValue()
                  );
               if (leftClickSound != null) {
                  leftClickSound.play(
                     this.getUiModule()
                        .leftClickVolumeSetting
                        .getValue()
                  );
               }
            }
         } else if (button == 1
            && this.getUiModule()
               .rightClickSetting
               .getValue()) {
            SoundClip rightClickSound = ClientContext.soundManager
               .getSound(
                  this.getUiModule()
                     .rightClickSoundSetting
                     .getValue()
               );
            if (rightClickSound != null) {
               rightClickSound.play(
                  this.getUiModule()
                     .rightClickVolumeSetting
                     .getValue()
               );
            }
         }
      }
   }

}
