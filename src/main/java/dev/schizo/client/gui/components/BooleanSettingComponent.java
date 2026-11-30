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
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;

public class BooleanSettingComponent extends SettingComponent<Boolean> implements KeyboardSettingControl {
   private final FloatAnimation enabledAnimation = new FloatAnimation();
   private boolean animationInitialized;

   @Override protected boolean canSkipClippedRender() {
      return this.getClass() == BooleanSettingComponent.class;
   }

   @Override protected void resetClippedHover() {
      super.resetClippedHover();
      this.animationInitialized = false;
   }

   private boolean refinedRow() {
      return (this.panel.isDocked() || this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel
         && this.getUiModule().styleSetting.getValue() == UIModule.StyleChoice.SCHIZO)
         && this.panel.getWidth() >= 70 && this.getBaseHeight() >= 12;
   }

   public BooleanSettingComponent(Panel panel, CloseState parentCloseState, Setting<Boolean> setting) {
      super(panel, parentCloseState, (BooleanSetting)setting);
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.isUnavailable()) {
         this.animationInitialized = false;
         return;
      }

      float enabledProgress = 0.0F;
      if (!this.setting.groupOnly) {
         boolean enabled = this.setting.getValue();
         if (!this.animationInitialized) {
            this.enabledAnimation.setValue(enabled ? 1.0F : 0.0F);
            this.animationInitialized = true;
         }
         this.enabledAnimation.setTarget(enabled, dev.schizo.client.gui.UiMotionPolicy.durationMillis(130L, this.getUiModule().getAnimationSpeed()));
         enabledProgress = this.enabledAnimation.getValue();
      }
      super.render(poseStack, mouseX, mouseY);
      if (this.refinedRow()) {
         renderRefinedRow(poseStack, enabledProgress);
         return;
      }
      if ((this.setting.getValue() || enabledProgress > 0.01D) && !this.setting.groupOnly) {
         GuiDrawUtils.fillRect(
            poseStack,
            this.panel
                  .getX()
               + this.getHorizontalPadding(),
            this.panel
                     .getY()
                  + this.yOffset
               + 0.5F,
            this.panel
                  .getX()
               + Math.max(
                  this.panel
                           .getWidth()
                        * enabledProgress
                     - 1.0F,
                  2.0F
               ),
            this.panel
                     .getY()
                  + this.yOffset
                  + this.getHeight()
               - 0.5F,
            this.getUiModule().colorSetting.getValue()
         );
      }

      String settingName = this.setting.getName();
      if (!settingName.isEmpty()) {
         this.renderWithTextScroll(
            poseStack,
            settingName,
            this.setting.groupOnly || this.setting.visibilityDependency
               ? 8 + (int)Math.ceil(FontRenderer.INSTANCE.getWidth(this.setting.groupOnly ? "..." : this.setting.expanded ? "-" : "+")) : 4,
            () -> FontRenderer.INSTANCE
               .drawWithShadow(
                  poseStack,
                  settingName,
                  this.panel
                        .getX()
                     + (4),
                  this.panel
                        .getY()
                     + this.getTextYOffset()
                     - this.getHoverAnimationValue()
                     + this.yOffset,
                  this.getUiModule()
                     .textColorSetting
                     .getValue()
               )
         );
      }

      if (this.setting.visibilityDependency && !this.setting.groupOnly) {
         String expansionIndicator = this.setting.expanded
            ? "-"
            : "+";
         FontRenderer.INSTANCE
            .drawWithShadow(
               poseStack,
               expansionIndicator,
               this.panel
                        .getX()
                     + this.panel
                        .getWidth()
                     - (4)
                  - FontRenderer.INSTANCE
                     .getWidth(expansionIndicator),
               this.panel
                     .getY()
                  + this.getTextYOffset()
                  - this.getHoverAnimationValue()
                  + this.yOffset,
               this.getUiModule()
                  .textColorSetting
                  .getValue()
            );
      }

      if (this.setting.groupOnly) {
         String groupIndicator = "...";
         FontRenderer.INSTANCE
            .drawWithShadow(
               poseStack,
               groupIndicator,
               this.panel
                        .getX()
                     + this.panel
                        .getWidth()
                     - (4)
                  - FontRenderer.INSTANCE
                     .getWidth(groupIndicator),
               this.panel
                     .getY()
                  + this.getTextYOffset()
                  - this.getHoverAnimationValue()
                  + this.yOffset,
               this.getUiModule()
                  .textColorSetting
                  .getValue()
            );
      }
   }

   private void renderRefinedRow(PoseStack pose, float progress) {
      float x = this.panel.getX(), y = this.panel.getY() + this.yOffset;
      float w = this.panel.getWidth(), h = this.getBaseHeight();
      boolean group = this.setting.groupOnly, dependency = this.setting.visibilityDependency;
      Color accent = this.getUiModule().colorSetting.getValue();
      float hover = StudioControlGeometry.clampProgress(this.getHoverAnimationValue());
      StudioControlStyle.softRect(pose, x + 3, y + 1, w - 6, h - 2,
         dev.schizo.client.render.ColorUtils.withAlpha(Color.WHITE, Math.round(8 + 14 * hover)));
      if (!group) {
         StudioControlStyle.toggle(pose, x + BooleanRowGeometry.toggleLeft(w, dependency),
            y + (h - 10) / 2, progress, accent);
      }
      FontRenderer font = FontRenderer.INSTANCE;
      String label = StudioControlStyle.fitText(this.setting.getName(), BooleanRowGeometry.labelWidth(w, group, dependency));
      font.drawWithoutShadow(pose, label, x + BooleanRowGeometry.LEFT, y + this.getTextYOffset(),
         this.getUiModule().textColorSetting.getValue());
      if (dependency || group) {
         String indicator = this.setting.expanded ? "-" : "+";
         float center = x + BooleanRowGeometry.expansionLeft(w) + BooleanRowGeometry.EXPANSION_WIDTH / 2;
         font.drawWithoutShadow(pose, indicator, center - font.getWidth(indicator) / 2,
            y + this.getTextYOffset(), accent);
      }
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      if (!this.panel.isExpanded() || !this.parentCloseState.isOpen() || !this.setting.isVisible()) return false;
      int panelY = this.panel.getY();
      int clipTop = panelY + this.panel.getHeaderHeight();
      int clipBottom = panelY + this.panel.getVisibleHeight();
      if (this.parentCloseState instanceof ModuleComponent module) {
         clipTop = Math.max(clipTop, panelY + module.getYOffset() + module.getBaseHeight());
         clipBottom = Math.min(clipBottom, panelY + module.getYOffset() + module.getHeight());
      }
      return BooleanRowGeometry.hitRow(mouseX, mouseY, this.panel.getX(), this.panel.getWidth(),
         panelY + this.yOffset, this.getBaseHeight(), clipTop, clipBottom);
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      // Closed rows may not render for many frames; reopen at the actual value.
      this.animationInitialized = false;
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         return;
      }

      if (!this.isMouseOver(mouseX, mouseY)) return;
      var action = BooleanRowGeometry.action(button, this.setting.groupOnly, this.setting.visibilityDependency,
         this.refinedRow(), mouseX - this.panel.getX(), this.panel.getWidth());
      if (action == BooleanRowGeometry.Action.NONE) return;
      super.mouseClicked(mouseX, mouseY, button);
      switch (action) {
         case TOGGLE -> this.setting.setValue(!this.setting.getValue());
         case EXPAND -> this.setting.expanded = !this.setting.expanded;
         case NONE -> { }
      }
   }


   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      switch (action) {
         case SECONDARY -> {
            if (!this.setting.visibilityDependency && !this.setting.groupOnly) return false;
            this.setting.expanded = !this.setting.expanded;
         }
         case ACTIVATE -> {
            if (this.setting.groupOnly) this.setting.expanded = !this.setting.expanded;
            else this.setting.setValue(!this.setting.getValue());
         }
         case DECREASE, INCREASE -> {
            if (this.setting.groupOnly) this.setting.expanded = action == KeyboardSettingControl.Action.INCREASE;
            else {
               boolean requested = action == KeyboardSettingControl.Action.INCREASE;
               if (this.setting.getValue() != requested) this.setting.setValue(requested);
            }
         }
      }
      return true;
   }
}
