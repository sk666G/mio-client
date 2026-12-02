/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.integrations.ModuleCompatibility;
import dev.schizo.client.integrations.MultiplayerCompatibilityWarnings;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.render.text.LanguageTable;
import dev.schizo.client.gui.components.EnumSettingComponent;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClickGuiScreen;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;

public abstract class SettingComponent<T> extends AbstractComponent {
   protected final FloatAnimation textScrollAnimation = new FloatAnimation();
   protected final CloseState parentCloseState;
   protected final Setting<T> setting;
   private final HoverScrollDelay textScrollDelay = new HoverScrollDelay();
   public boolean editing;
   private boolean previouslyUnavailable;

   @Override
   public int getHeight() {
      return !this.setting
            .isVisible()
         ? 0
         : this.getBaseHeight();
   }

   public boolean isUnavailable() {
      boolean unavailable = !this.setting
            .isVisible()
         || this.parentCloseState.isClosed();
      if (unavailable) {
         this.setting.expanded = false;
         if(!this.previouslyUnavailable) this.cancelInput();
      }
      this.previouslyUnavailable=unavailable;

      return unavailable;
   }

   @Override public void cancelInput() {
      this.editing=false;
      this.resetTextScroll();
      var gui=this.getClickGui();
      if(gui!=null && gui.getEditingSetting()==this) gui.setEditingSetting(null);
   }

   /** Opt in only for controls whose rendering has no required hidden side effects. */
   protected boolean canSkipClippedRender() { return false; }

   protected void resetClippedHover() {
      this.hovered = false;
      this.hoverAnimation.setValue(0F);
      this.resetTextScroll();
   }

   public Setting<T> getSetting() {
      return this.setting;
   }

   protected ClickGuiScreen getClickGui() {
      return ClientContext.getClickGui();
   }

   public CloseState getParentCloseState() {
      return this.parentCloseState;
   }

   public SettingComponent(Panel panel, Setting<T> setting) {
      this(panel, () -> false, setting);
   }

   public SettingComponent(Panel panel, CloseState parentCloseState, Setting<T> setting) {
      super(panel, 0);
      this.parentCloseState = parentCloseState;
      this.setting = setting;
   }

   private void resetTextScroll() {
      this.textScrollDelay.reset();
      this.textScrollAnimation.setValue(0F);
   }

   private float updateTextScroll(float overflow) {
      if (overflow <= 0F) {
         this.resetTextScroll();
         return 0F;
      }
      float target = this.textScrollDelay.ready(this.hovered) ? overflow : 0F;
      float sampled = this.textScrollAnimation.getValue();
      float bounded = MeasuredControlText.clampScroll(sampled, overflow);
      if (bounded != sampled) this.textScrollAnimation.setValue(bounded);
      if (this.textScrollAnimation.needsTimedTarget(target)) {
         this.textScrollAnimation.setTarget(target, dev.schizo.client.gui.UiMotionPolicy.durationMillis(
            500L, this.getUiModule().getAnimationSpeed()));
      }
      return MeasuredControlText.clampScroll(this.textScrollAnimation.getValue(), overflow);
   }

   protected void renderWithTextScroll(PoseStack poseStack, String text, Runnable renderer) {
      this.renderWithTextScroll(poseStack, text, 4, renderer);
   }

   /** The label begins four pixels from the left; reserve space for adjacent controls. */
   protected void renderWithTextScroll(PoseStack poseStack, String text, int rightInset, Runnable renderer) {
      int width = Math.max(0, this.panel.getWidth() - 4 - Math.max(4, rightInset));
      if (width <= 0) {
         this.resetTextScroll();
         return;
      }
      float textWidth = StudioControlStyle.measureTextOrNaN(text);
      float overflow = MeasuredControlText.scrollOverflow(textWidth, width);
      float scroll = this.updateTextScroll(overflow);
      // Only a valid measurement can prove that clipping is unnecessary.
      if (Float.isFinite(textWidth) && overflow <= 0F) {
         renderer.run();
         return;
      }
      poseStack.pushPose();
      try {
         GuiDrawUtils.flush();
         ScissorStack.pushIntersection(this.panel.getX() + 4, this.panel.getY() + this.yOffset,
            width, this.getBaseHeight());
         try {
            if (scroll != 0F) poseStack.translate(-scroll, 0.0F, 0.0F);
            renderer.run();
         } finally {
            try { GuiDrawUtils.flush(); }
            finally { ScissorStack.pop(); }
         }
      } finally {
         poseStack.popPose();
      }
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      this.renderWithLabelTooltip(poseStack, mouseX, mouseY, null);
   }

   /** Supplement, rather than replace, existing descriptions and compatibility notices. */
   protected void renderWithLabelTooltip(PoseStack poseStack, double mouseX, double mouseY, String fullLabel) {
      boolean mouseOver = this.isMouseOver(mouseX, mouseY);
      String tooltip = null;
      if (mouseOver && this.parentCloseState instanceof ModuleComponent parentModule) {
         if (this.getUiModule().descriptionsSetting.getValue()
            && this.getUiModule().settingsSetting.getValue()) {
            String moduleConfigName = parentModule.getModule().getConfigName();
            String settingConfigName = this.setting.getConfigName();
            LanguageTable translations = ClientContext.languageTable;
            tooltip = translations.getTranslation(
               "descriptions.settings.%s.%s".formatted(moduleConfigName, settingConfigName)
            );
         }

         if (MultiplayerCompatibilityWarnings.isMultiplayerSession()) {
            ModuleCompatibility.SettingAssessment assessment = ModuleCompatibility.assessSetting(
               parentModule.getModule().getClass(),
               this.setting.getConfigName()
            );
            if (!assessment.individuallyReviewed()) {
               String className = parentModule.getModule().getClass().getSimpleName();
               String compatibilityWarning = "Multiplayer review: "
                  + assessment.classification() + " setting '"
                  + this.setting.getConfigName() + "'. Parent module: "
                  + assessment.inheritedModuleClassification() + ". "
                  + assessment.reason()
                  + " See ;compat module " + className + ".";
               tooltip = tooltip == null || tooltip.isBlank()
                  ? compatibilityWarning
                  : tooltip + "\n\n" + compatibilityWarning;
            }
         }

      }
      if (mouseOver) {
         tooltip = SettingTooltipText.withFullLabel(fullLabel, tooltip);
         if (tooltip != null && !tooltip.isBlank() && this.getClickGui() != null) {
            this.getClickGui().setTooltipText(tooltip);
         }
      }

      this.renderWithHover(poseStack, mouseX, mouseY, mouseOver);
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (!this.isUnavailable()) {
         super.mouseClicked(mouseX, mouseY, button);
      }
   }

}
