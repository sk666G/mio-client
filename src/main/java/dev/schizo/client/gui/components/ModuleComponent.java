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
import dev.schizo.client.utils.InterpolatedFloat;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.gui.components.RegistrySetSettingComponent;
import dev.schizo.client.gui.components.ComponentFlag;
import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.config.ModulePresetCodec;
import dev.schizo.client.gui.components.EnumSettingComponent;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.utils.ClampedInterpolatedFloat;
import dev.schizo.client.gui.components.ColorSettingComponent;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.components.AbstractComponent;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.gui.components.NumericSettingComponent;
import dev.schizo.client.gui.components.StringSettingComponent;
import dev.schizo.client.utils.collections.NamedIdentifier;
import dev.schizo.client.utils.KeyUtils;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.Module;
import dev.schizo.client.managers.ModulePreferencesRegistry;
import dev.schizo.client.modules.PermanentModule;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.settings.RegistrySetSetting;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;

public class ModuleComponent extends AbstractComponent implements CloseState {
   public final ArrayList<GuiElement> children = new ArrayList<>();
   public final InterpolatedFloat heightAnimation = new InterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(),
      true,
      180L
   );
   private final FloatAnimation enabledAnimation = new FloatAnimation();
   private boolean enabledAnimationInitialized;
   private final KeybindLabelCache keybindStatus = new KeybindLabelCache();
   private final KeybindLabelCache tooltipKeybindStatus = new KeybindLabelCache();
   private final SearchHighlight searchHighlight = new SearchHighlight();
   protected final Module module;
   private boolean copyShortcutHovered;
   private boolean requestedOpen;
   public float animatedHeight;

   @Override
   public void setYOffset(int yOffset) {
      this.layoutAt(yOffset);
   }

   /** Position the row and its settings, returning its height from the same base-height sample. */
   public final int layoutAt(int yOffset) {
      this.yOffset = yOffset;
      int baseHeight = this.getBaseHeight();
      int childY = this.yOffset + baseHeight;
      if (this.requestedOpen || this.animatedHeight > baseHeight) {
         for (GuiElement child : this.children) {
            child.setYOffset(childY);
            childY += child.getHeight();
         }
      }
      return Math.max(baseHeight, (int)this.animatedHeight);
   }

   @Override
   public int getBaseHeight() {
      var ui = this.getUiModule();
      boolean compact = this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel
         && !this.panel.isDocked() && ui.compactSetting.getValue();
      return dev.schizo.client.gui.FloatingPanelDensity.rowHeight(
         ui.styleSetting.getValue().getHeightPadding(), FontRenderer.INSTANCE.getHeight(), compact);
   }

   @Override
   public int getHeight() {
      return Math.max(this.getBaseHeight(), (int)this.animatedHeight);
   }

   /** Commit row geometry before a density/style reflow, without replaying stale heights. */
   public void synchronizeLayoutHeight() {
      int target = this.calculateTargetHeight();
      this.heightAnimation.setValue(target);
      this.animatedHeight = target;
   }

   public void setOpen(boolean open) {
      boolean wasOpen=this.requestedOpen;
      this.requestedOpen = open;
      if(wasOpen&&!open) this.cancelInput();
   }

   @Override public void cancelInput() {
      this.clearFramePointer();
      this.children.forEach(child -> child.cancelInput());
   }

   /** Keep the original floating columns clear; favorites remain in Quick Access. */
   private boolean showRowFavorites() {
      return ModuleRowText.showFavoriteControl(this.panel.isDocked(), ClientContext.modulePreferencesRegistry != null);
   }

   private boolean isFavoriteHandleHovered(double mouseX, double mouseY) {
      if (!this.showRowFavorites() || !this.isMouseOver(mouseX, mouseY)) return false;
      float left = ModuleRowText.favoriteLeft(this.panel.getX() + this.panel.getWidth(), this.hasExpandIndicator());
      float right = left + 14.0F;
      float top = this.panel.getY() + this.yOffset;
      float bottom = top + this.getBaseHeight();
      return mouseX >= left && mouseX <= right && mouseY >= top && mouseY <= bottom;
   }

   private boolean hasExpandIndicator() {
      return this.getUiModule().gearSetting.getValue() && !this.children.isEmpty();
   }

   public void startSearchHighlight() {
      this.searchHighlight.start();
   }

   public boolean canFocusSetting(GuiElement child) {
      if (!this.isOpen() || !this.children.contains(child) || !(child instanceof KeyboardSettingControl)) return false;
      if (child instanceof SettingComponent<?> setting) return !setting.isUnavailable() && setting.getHeight() > 0;
      if (child instanceof KeybindComponent bind) return bind.captureAvailable() && bind.getHeight() > 0;
      return false;
   }

   public java.util.List<GuiElement> keyboardSettings() {
      return this.children.stream().filter(this::canFocusSetting).toList();
   }

   public void activateKeyboard() {
      if (this.isLeftClickEligible()) this.module.toggle();
   }

   public Module getModule() {
      return this.module;
   }

   @Override
   public void keyPressed(int keyCode) {
      this.handleCopyShortcut(keyCode);
      this.children
         .forEach(child -> child.keyPressed(keyCode));
   }

   public void toggleOpen() {
      this.setOpen(
         !this.requestedOpen
      );
      if (this.requestedOpen
         && !ClientContext.getClickGui()
            .openModuleComponents
            .contains(this)) {
         ClientContext.getClickGui()
            .openModuleComponents
            .add(this);
      }

      this.panel
         .updateLayout();
   }

   private int calculateTargetHeight() {
      int height = this.getBaseHeight();
      if (this.requestedOpen) {
         for (GuiElement child : this.children) {
            height += child.getHeight();
         }
      }

      return height;
   }

   private void handleCopyShortcut(int keyCode) {
      if (this.copyShortcutHovered
         && KeyUtils.isControlDown()
         && keyCode
            == 67) {
         ModulePresetCodec codec = ClientContext.configurationManager
            .getModulePresetCodec();
         String encodedModule = codec.encode(this.module);
         ClientAccess.schizoMinecraft.keyboardHandler.setClipboard(encodedModule);
      }
   }

   public ModuleComponent(Module module, Panel panel, int yOffset) {
      super(panel, yOffset);
      this.module = module;
      int childY = this.yOffset
         + this.getBaseHeight();

      for (Object entry : module.getSettings()) {
         Setting<?> setting = (Setting<?>)entry;
         SettingComponent<?> component = this.createSettingComponent(panel, setting);
         if (component != null) {
            component.setYOffset(childY);
            component.addFlags(new ComponentFlag[]{ComponentFlag.PADDING_SHIFT});
            this.children.add(component);
         }

         childY += 11;
      }

      if (!(module instanceof HudWidgetModule) && !(module instanceof PermanentModule)) {
         this.children.add(new KeybindComponent(childY, this));
      }

      this.heightAnimation
         .setValue(
            this.calculateTargetHeight()
         );
   }

   @Override
   public boolean equals(Object other) {
      if (this == other) {
         return true;
      }
      if (other == null || this.getClass() != other.getClass()) {
         return false;
      }
      ModuleComponent component = (ModuleComponent)other;
      return Objects.equals(this.module, component.module);
   }

   @Override
   public int hashCode() {
      return Objects.hashCode(this.module);
   }

   @Override
   public void init() {
      for (GuiElement child : this.children) {
         child.init();
      }
   }

   @Override
   public boolean isClosed() {
      return !(this.animatedHeight > this.getBaseHeight() + 1) && !this.requestedOpen;
   }

   private void renderButtonBackground(PoseStack poseStack, float enabledProgress) {
      if (this.getUiModule().elementGradientSetting.getValue()
         )
       {
         Color buttonColor = this.getUiModule()
            .buttonSetting
            .getValue();
         int gradientStart = ColorUtils.scaledAlphaArgb(buttonColor, 0.1F);
         GuiDrawUtils.fillVerticalGradient(
            poseStack,
            this.panel
                  .getX()
               + 1,
            this.panel
                     .getY()
                  + this.yOffset
               + 0.5F,
            (
                  this.panel
                        .getWidth()
                     - (2)
               )
               * enabledProgress,
            this.getBaseHeight()
               - 0.5F,
            gradientStart,
            gradientStart & 0x00FFFFFF
         );
      } else {
         float right = this.panel
                  .getX()
               + this.panel
                  .getWidth()
            - 1.0F;
         GuiDrawUtils.fillRect(
            poseStack,
            Math.min(
               this.panel
                        .getX()
                     + 1
                  + this.panel
                        .getWidth()
                     * enabledProgress,
               right
            ),
            this.panel
                     .getY()
                  + this.yOffset
               + 0.5F,
            right,
            this.panel
                     .getY()
                  + this.yOffset
                  + this.getBaseHeight()
               - 0.5F,
            this.getUiModule().buttonSetting.getValue()
         );
      }
   }

   @Nullable
   private SettingComponent<?> createSettingComponent(
      Panel panel, Setting<?> setting
   ) {
      return switch (setting) {
         case RegistrySetSetting<?> value -> new RegistrySetSettingComponent<>(panel, this, value);
         case dev.schizo.client.settings.BooleanSetting value -> new BooleanSettingComponent(panel, this, value);
         case dev.schizo.client.settings.NumberSetting<?> value -> new NumericSettingComponent<>(panel, this, value);
         case dev.schizo.client.settings.ColorSetting value -> new ColorSettingComponent(panel, this, value);
         case dev.schizo.client.settings.StringSetting value -> new StringSettingComponent(panel, this, value);
         case dev.schizo.client.settings.EnumSetting<?> value -> new EnumSettingComponent<>(panel, this, value);
         case dev.schizo.client.settings.IdentifierSetting value -> new SoundSettingComponent(panel, this, value);
         default -> null;
      };
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      super.render(poseStack, mouseX, mouseY);
      boolean moduleEnabled = this.module instanceof UIModule || this.module.isToggled();
      if (!this.enabledAnimationInitialized) {
         this.enabledAnimation.setValue(moduleEnabled ? 1.0F : 0.0F);
         this.enabledAnimationInitialized = true;
      }
      if (this.enabledAnimation.needsTimedTarget(moduleEnabled)) {
         this.enabledAnimation.setTarget(moduleEnabled, dev.schizo.client.gui.UiMotionPolicy.durationMillis(150L,
            this.getUiModule().getAnimationSpeed()));
      }

      boolean gradientEnabled = this.getUiModule()
         .elementGradientSetting
         .getValue();
      float enabledProgress = this.enabledAnimation.getValue();
      boolean docked = this.panel.isDocked();
      boolean refined = !docked && this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel;
      int baseHeight = this.getBaseHeight();
      if (docked) {
         float x = this.panel.getX();
         float y = this.panel.getY() + this.yOffset;
         float right = x + this.panel.getWidth();
         Color accent = this.getUiModule().colorSetting.getValue();
         float progress = Math.max(0.0F, Math.min(1.0F, enabledProgress));
         float hover = Math.max(0.0F, Math.min(1.0F, this.getHoverAnimationValue()));
         int fillAlpha = Math.round(26.0F * hover + 35.0F * progress);
         if (fillAlpha > 0) {
            GuiDrawUtils.fillRect(poseStack, x + 2, y + 1, right - 2, y + baseHeight - 1,
               ColorUtils.withAlphaArgb(progress > 0.01F ? accent : Color.WHITE, fillAlpha));
         }
         if (progress > 0.01F) {
            GuiDrawUtils.fillRect(poseStack, x + 2, y + 3, x + 4, y + baseHeight - 3,
               ColorUtils.withAlphaArgb(accent, Math.round(220.0F * progress)));
         }
         GuiDrawUtils.fillRect(poseStack, x + 8, y + baseHeight - 0.5F, right - 8, y + baseHeight,
            0x302E3038);
      } else if (refined) {
         float x = this.panel.getX(), y = this.panel.getY() + this.yOffset;
         float width = this.panel.getWidth() - 4.0F;
         float progress = Math.max(0.0F, Math.min(1.0F, enabledProgress));
         float hover = Math.max(0.0F, Math.min(1.0F, this.getHoverAnimationValue()));
         Color accent = this.getUiModule().colorSetting.getValue();
         Color enabled = this.getUiModule().enabledSetting.getValue();
         int alpha = Math.round(enabled.getAlpha() * progress);
         if (progress > 0.001F && alpha > 0) {
            if (gradientEnabled) {
               GuiDrawUtils.fillHorizontalGradient(poseStack, x + 2, y + 1, width, baseHeight - 2,
                  ColorUtils.withAlphaArgb(enabled, alpha), ColorUtils.withAlphaArgb(enabled, alpha / 4));
            } else {
               GuiDrawUtils.fillRect(poseStack, x + 2, y + 1, x + 2 + width,
                  y + baseHeight - 1, ColorUtils.withAlphaArgb(enabled, alpha));
            }
         }
         // Composite hover over the activation surface so enabled rows remain responsive.
         int hoverAlpha = Math.round(accent.getAlpha() * 0.28F * hover);
         if (hover > 0.001F && hoverAlpha > 0) {
            GuiDrawUtils.fillRect(poseStack, x + 2, y + 1, x + 2 + width, y + baseHeight - 1,
               ColorUtils.withAlphaArgb(accent, hoverAlpha));
         }
         int railAlpha = Math.round(accent.getAlpha() * progress);
         if (progress > 0.001F && railAlpha > 0) {
            GuiDrawUtils.fillRect(poseStack, x + 2, y + 2, x + 3.5F, y + baseHeight - 2,
               ColorUtils.withAlphaArgb(accent, railAlpha));
         }
      } else {
         if (this.module.isToggled()
            || enabledProgress > 0.01D) {
            GuiDrawUtils.fillRect(
               poseStack,
               this.panel
                     .getX()
                  + 1.0F,
               this.panel
                        .getY()
                     + this.yOffset
                  + 0.5F,
               this.panel
                     .getX()
                  + (
                        this.panel
                              .getWidth()
                           - 1.0F
                     )
                     * enabledProgress,
               this.panel
                        .getY()
                     + this.yOffset
                     + baseHeight
                  - 0.5F,
               this.getUiModule().enabledSetting.getValue()
            );
         }

         if (gradientEnabled) {
            this.renderButtonBackground(poseStack, 1.0F);
         } else if (enabledProgress
            < 1.0F) {
            this.renderButtonBackground(poseStack, enabledProgress);
         }

      }

      float highlightProgress = this.searchHighlight.sample(dev.schizo.client.gui.UiMotionPolicy.isReducedMotion());
      if (highlightProgress > 0F) {
         GuiDrawUtils.fillRect(
            poseStack,
            this.panel
                  .getX()
               + 1.0F,
            this.panel
                     .getY()
                  + this.yOffset
               + 0.5F,
            this.panel
                     .getX()
                  + this.panel
                     .getWidth()
               - 1.0F,
            this.panel
                     .getY()
                  + this.yOffset
                  + baseHeight
               - 0.5F,
            ColorUtils.withAlphaArgb(this.getUiModule().colorSetting.getValue(),
               Math.round(90.0F * Math.max(0.0F, Math.min(1.0F, highlightProgress))))
         );
      }

      if (ClientContext.getClickGui().isKeyboardFocused(this)) {
         float left = this.panel.getX() + 2, top = this.panel.getY() + this.yOffset + 1;
         GuiDrawUtils.drawRectOutline(poseStack, left, top, this.panel.getX() + this.panel.getWidth() - 3,
            top + baseHeight - 2, Color.WHITE);
      }

      FontRenderer font = FontRenderer.INSTANCE;
      ModulePreferencesRegistry preferences = ClientContext.modulePreferencesRegistry;
      boolean favoriteVisible = this.showRowFavorites();
      boolean expandVisible = this.hasExpandIndicator();
      float rowX = this.panel.getX();
      float right = rowX + this.panel.getWidth();
      float textX = rowX + ModuleRowText.nameInset(refined);
      float textY = this.panel.getY() + this.yOffset + this.getTextYOffset();
      float labelWidth = ModuleRowText.labelWidth(this.panel.getWidth(), favoriteVisible, expandVisible, refined);
      String name = this.module.getName();
      Color textColor = this.module.isToggled() ? this.getUiModule().enabledColorSetting.getValue()
         : this.getUiModule().textColorSetting.getValue();
      // Keep normal-size names whenever possible; a slight reduction can recover
      // borderline labels without moving the favorite or expand hit targets.
      float nameWidth = StudioControlStyle.measureTextOrNaN(name);
      float nameScale = refined ? ModuleRowText.nameScale(nameWidth, labelWidth) : 1F;
      String label = nameScale < 1F ? name : StudioControlStyle.fitText(name, labelWidth);
      if (!label.isEmpty()) {
         if (nameScale == 1F) {
            font.drawWithShadow(poseStack, label, textX, textY, textColor);
         } else {
            float nameY = textY + (1F - nameScale) * font.getHeight() / 2F;
            font.drawWithShadow(poseStack, label, textX, nameY, nameScale, textColor);
         }
      }

      String status = "";
      String visibleStatus = "";
      if (label.equals(name)) {
         boolean beta = this.module.isWip();
         status = beta ? "beta" : "";
         if (this.getUiModule().bindsSetting.getValue()) {
            var binding = this.module.getKeybind();
            if (binding.code() != -1) {
               status = this.keybindStatus.format(binding, beta ? "beta " : "", true);
            }
         }
      }
      if (!status.isEmpty() && label.equals(name)) {
         float statusScale = font.isCustomRendererAvailable() ? 0.65F : 0.5F;
         float labelPixels = (Float.isFinite(nameWidth) ? nameWidth : StudioControlStyle.measureText(label)) * nameScale;
         float available = labelWidth - labelPixels - 3;
         String fitted = refined
            ? ModuleRowText.fitStatus(status, available / statusScale, StudioControlStyle::measureTextOrNaN)
            : StudioControlStyle.fitText(status, available / statusScale);
         visibleStatus = fitted;
         if (!fitted.isEmpty()) {
            float statusY = textY + (1.0F - statusScale) * font.getHeight() / 2.0F;
            font.drawWithShadow(poseStack, fitted, textX + labelPixels + 3, statusY,
               statusScale, this.getUiModule().textColorSetting.getValue());
         }
      }
      if (expandVisible) {
         if (refined) {
            // Match the fixed geometry of the category-header plus/minus.
            float cx = ModuleRowText.indicatorCenterX(right);
            float cy = this.panel.getY() + this.yOffset + baseHeight / 2F;
            Color color = this.getUiModule().textColorSetting.getValue();
            GuiDrawUtils.fillRect(poseStack, cx - 3, cy - 0.5F, cx + 3, cy + 0.5F, color);
            if (!this.requestedOpen) {
               // Draw disjoint strokes to avoid doubling translucent palette alpha.
               GuiDrawUtils.fillRect(poseStack, cx - 0.5F, cy - 3, cx + 0.5F, cy - 0.5F, color);
               GuiDrawUtils.fillRect(poseStack, cx - 0.5F, cy + 0.5F, cx + 0.5F, cy + 3, color);
            }
         } else {
            String indicator = this.requestedOpen ? "-" : "+";
            font.drawWithShadow(poseStack, indicator, right - 4 - StudioControlStyle.measureText(indicator), textY,
               this.getUiModule().textColorSetting.getValue());
         }
      }
      if (favoriteVisible) {
         boolean favorite = preferences.isFavorite(this.module);
         String glyph = favorite ? "★" : "☆";
         float left = ModuleRowText.favoriteLeft(right, expandVisible);
         Color color = favorite ? ColorUtils.getThemeColor()
            : ColorUtils.withAlpha(this.getUiModule().textColorSetting.getValue(), 125);
         font.drawWithShadow(poseStack, glyph, left + (14 - StudioControlStyle.measureText(glyph)) / 2, textY, color);
      }

      int bodyHeight = dev.schizo.client.gui.AnimatedRowClip.bodyHeight(this.animatedHeight, baseHeight);
      if (bodyHeight > 0) {
         boolean posePushed = false;
         boolean clipPushed = false;
         try {
            boolean bodyHover = this.acceptsBodyPress(mouseX, mouseY);
            double childMouseX = bodyHover ? mouseX : -1, childMouseY = bodyHover ? mouseY : -1;
            int clipTop = Math.max(this.panel.getHeaderHeight(), this.yOffset + baseHeight);
            int clipBottom = Math.min(this.panel.getVisibleHeight(), this.yOffset + baseHeight + bodyHeight);
            boolean category = this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel;
            for (GuiElement child : this.children) {
               if (category) {
                  if (child instanceof SettingComponent<?> settingRow
                     && dev.schizo.client.gui.AnimatedRowClip.shouldCull(settingRow.canSkipClippedRender(),
                        child.getYOffset(), child.getHeight(), clipTop, clipBottom, 2)) {
                     settingRow.resetClippedHover();
                     continue;
                  }
                  if (child instanceof KeybindComponent keybindRow
                     && dev.schizo.client.gui.AnimatedRowClip.shouldCull(keybindRow.canSkipClippedRender(),
                        child.getYOffset(), child.getHeight(), clipTop, clipBottom, 2)) {
                     keybindRow.resetClippedHover();
                     continue;
                  }
               }
               // Fully culled bodies need neither a batch boundary nor a scissor scope.
               // Active/side-effectful controls still enter the normal drawing path.
               if (!clipPushed) {
                  poseStack.pushPose();
                  posePushed = true;
                  GuiDrawUtils.flush();
                  ScissorStack.pushIntersection(this.panel.getX(),
                     this.panel.getY() + this.yOffset + baseHeight,
                     this.panel.getWidth() - 1, bodyHeight);
                  clipPushed = true;
               }
               child.render(poseStack, childMouseX, childMouseY);
               if (ClientContext.getClickGui().isKeyboardSettingFocused(this, child) && child instanceof AbstractComponent row) {
                  float left = this.panel.getX() + 3, top = this.panel.getY() + child.getYOffset() + 1;
                  GuiDrawUtils.flush();
                  GuiDrawUtils.drawRectOutline(poseStack, left, top, this.panel.getX() + this.panel.getWidth() - 4,
                     top + row.getBaseHeight() - 2, Color.WHITE);
               }
            }
         } finally {
            try {
               if (clipPushed) {
                  try {
                     GuiDrawUtils.flush();
                  } finally {
                     ScissorStack.pop();
                  }
               }
            } finally {
               if (posePushed) poseStack.popPose();
            }
         }
      }
      if (this.isFavoriteHandleHovered(mouseX, mouseY)) {
         boolean favorite = preferences != null && preferences.isFavorite(this.module);
         ClientContext.getClickGui().setTooltipText(
            favorite ? "Remove from favourites" : "Add to favourites"
         );
      } else if (this.isMouseOver(mouseX, mouseY)) {
         String fullStatus = "";
         if (refined && this.getUiModule().bindsSetting.getValue()) {
            var binding = this.module.getKeybind();
            if (binding.code() != -1) fullStatus = this.tooltipKeybindStatus.format(binding, "", true);
         }
         String title = fullStatus.isEmpty() ? name : name + " " + fullStatus;
         if (this.getUiModule().descriptionsSetting.getValue()) {
            ClientContext.getClickGui().setTooltipText(
               title + "\n" + this.module.getDescription() + "\n" + this.module.getRuntimeStatus());
         } else if (refined && (!label.equals(name) || (!fullStatus.isEmpty() && !visibleStatus.contains(fullStatus)))) {
            // Full names and shortcuts remain discoverable even without descriptions.
            ClientContext.getClickGui().setTooltipText(title);
         }
      }
   }

   @Override
   public boolean isOpen() {
      return this.requestedOpen;
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      super.mouseClicked(mouseX, mouseY, button);
      if (this.isMouseOver(mouseX, mouseY)
         && !ClientContext.getClickGui()
            .getSearchBox()
            .getValue()
            .isEmpty()) {
         this.startSearchHighlight();
      }

      if (button == 0 && this.isFavoriteHandleHovered(mouseX, mouseY)) {
         ModulePreferencesRegistry preferences = ClientContext.modulePreferencesRegistry;
         if (preferences != null) {
            preferences.toggleFavorite(this.module);
            return;
         }
      }

      if (this.isMouseOver(mouseX, mouseY)
         && button == 0
         && this.isLeftClickEligible()) {
         this.module.toggle();
      }

      if (this.isMouseOver(mouseX, mouseY) && button == 1) {
         this.toggleOpen();
         return;
      }

      if (this.acceptsBodyPress(mouseX, mouseY)) {
         this.children.forEach(child -> child.mouseClicked(mouseX, mouseY, button));
      }
   }

   private boolean acceptsBodyPress(double mouseX, double mouseY) {
      int baseHeight = this.getBaseHeight();
      int top = this.panel.getY() + this.yOffset + baseHeight;
      int bodyHeight = dev.schizo.client.gui.AnimatedRowClip.bodyHeight(this.animatedHeight, baseHeight);
      return this.requestedOpen && this.panel.isExpanded()
         && dev.schizo.client.gui.AnimatedRowClip.contains(mouseX, mouseY, this.panel.getX(),
            Math.max(0, this.panel.getWidth() - 1), top, bodyHeight,
            this.panel.getY() + this.panel.getHeaderHeight(), this.panel.getY() + this.panel.getVisibleHeight());
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      if (this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel && !this.panel.isDocked()) {
         int panelY = this.panel.getY();
         return ModuleRowText.visibleRowHit(mouseX, mouseY, this.panel.getX(), this.panel.getWidth(),
            panelY + this.yOffset, this.getBaseHeight(), panelY + this.panel.getHeaderHeight(),
            panelY + this.panel.getVisibleHeight());
      }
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
                  + this.getBaseHeight()
                  + this.yOffset
            );
   }

   /** Sample height before the category assigns row positions. */
   public void prepareFrameHeight() {
      int targetHeight = this.calculateTargetHeight();
      if (FontRenderer.INSTANCE.isFontLoading()) {
         this.heightAnimation.setValue(targetHeight);
      } else {
         this.heightAnimation.setTarget(targetHeight);
      }

      this.animatedHeight = this.heightAnimation.updateAndGet();
   }

   @Override
   public void update(double mouseX, double mouseY) {
      this.prepareFrameHeight();
      this.updateFramePointer(mouseX, mouseY);
   }

   public void clearFramePointer() {
      this.copyShortcutHovered = false;
      this.hovered = false;
   }

   public void updateFramePointer(double mouseX, double mouseY) {
      this.updateFramePointer(mouseX, mouseY, true);
   }

   public void updateFramePointer(double mouseX, double mouseY, boolean visible) {
      if (visible) {
         if (this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel && !this.panel.isDocked()) {
            int panelY = this.panel.getY();
            this.copyShortcutHovered = ModuleRowText.visibleRowHit(mouseX, mouseY, this.panel.getX(),
               this.panel.getWidth(), panelY + this.yOffset, this.getHeight(),
               panelY + this.panel.getHeaderHeight(), panelY + this.panel.getVisibleHeight());
         } else {
            this.copyShortcutHovered = super.isMouseOver(mouseX, mouseY);
         }
      } else this.clearFramePointer();
      if (this.requestedOpen) {
         for (GuiElement child : this.children) child.update(mouseX, mouseY);
      }
   }

   @Override
   public void charTyped(char character) {
      this.children
         .forEach(child -> child.charTyped(character));
   }

   @Override
   public void mouseScrolled(double mouseX, double mouseY, double amount) {
      for (GuiElement child : this.children) {
         child.mouseScrolled(mouseX, mouseY, amount);
      }
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      this.children
         .forEach(child -> child.mouseReleased(mouseX, mouseY, button));
   }

}
