/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.utils.ClampedInterpolatedFloat;
import dev.schizo.client.utils.ExperimentalFeatures;
import dev.schizo.client.gui.components.EnumOptionRow;
import dev.schizo.client.config.EnumJsonConverter;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.utils.InterpolatedFloat;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.EnumSetting;
import dev.schizo.client.settings.NamedEntry;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;

public class EnumSettingComponent<E extends Enum<E> & NamedEntry> extends SettingComponent<E> implements KeyboardSettingControl {
   private final ArrayList<EnumOptionRow<E>> optionRows = new ArrayList<>();
   // Animate the logical row index, not pixels, so font/row-height changes
   // cannot leave the highlight using geometry from the previous frame.
   private final InterpolatedFloat selectionIndexAnimation = new InterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(), true, 130L
   );
   private final ClampedInterpolatedFloat fillAnimation = new ClampedInterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(), true, 110L
   );
   private boolean expanded = false;
   private int componentYOffset;
   private int optionRowHeight = -1;
   private final ArrayList<E> selectableValues = new ArrayList<>();
   private int selectedIndex;
   private final int selectableValueCount;

   private E nextValue() {
      return EnumDropdownGeometry.next(this.selectableValues, this.setting.getValue());
   }

   public void setSelectedIndex(int index) {
      this.selectedIndex = index;
   }

   @Override
   public void setYOffset(int yOffset) {
      super.setYOffset(yOffset);
      this.componentYOffset = yOffset;
      this.refreshOptionOffsets();
   }

   @Override
   public int getHeight() {
      if (this.isUnavailable()) {
         this.selectionIndexAnimation.setValue(-1.0F);
         return 0;
      } else {
         return this.expanded
            ? this.getBaseHeight()
               + this.selectableValueCount
                  * this.getBaseHeight()
               + 1
            : super.getHeight();
      }
   }

   public EnumSettingComponent(Panel panel, CloseState parentCloseState, EnumSetting<E> setting) {
      super(panel, parentCloseState, setting);
      int rowYOffset = this.getBaseHeight();
      int selectableIndex = 0;

      for (E candidate : this.setting
            .getDefaultValue()
         .getDeclaringClass()
         .getEnumConstants()) {
         if (!ExperimentalFeatures.isEnumConstantHidden(candidate)) {
            this.selectableValues.add(candidate);
            this.optionRows
               .add(
                  new EnumOptionRow<>(
                     this,
                     candidate,
                     EnumJsonConverter.getName(candidate),
                     rowYOffset,
                     selectableIndex
                  )
               );
            rowYOffset += this.getBaseHeight();
            selectableIndex++;
         }
      }

      this.selectableValueCount = selectableIndex;
   }

   @Override
   public void init() {
      this.refreshSelection();
      this.selectionIndexAnimation.setValue(this.selectedIndex);
      this.refreshOptionOffsets();
   }

   public int getY() {
      return this.panel.getY() + this.componentYOffset;
   }

   public int getX() {
      return this.panel.getX();
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.isUnavailable()) {
         this.fillAnimation.setValue(false);
         return;
      }

      if (this.refinedRow()) {
         this.refreshSelection();
         this.refreshOptionOffsets();
         this.renderRefinedRow(poseStack, mouseX, mouseY);
         return;
      }
      super.render(poseStack, mouseX, mouseY);
      this.refreshSelection();
      this.refreshOptionOffsets();
      this.fillAnimation
         .setTarget(true);
      if (this.expanded && this.selectedIndex >= 0) {
         float selectionOffset = this.sampleSelectionOffset();
         float firstRowY = this.panel
                  .getY()
               + this.componentYOffset
               + this.getBaseHeight()
            - 0.5F;
         GuiDrawUtils.fillRect(
            poseStack,
            this.panel
                  .getX()
               + this.getHorizontalPadding()
               + 1,
            Math.max(selectionOffset + firstRowY, firstRowY),
            this.panel
                  .getX()
               + this.panel
                  .getWidth()
               - (2),
            this.panel
                     .getY()
                  + this.componentYOffset
                  + this.getBaseHeight()
                     * (2)
               + selectionOffset
               - 0.5F,
            this.getUiModule().colorSetting.getValue()
         );
      } else {
         this.selectionIndexAnimation.setValue(this.selectedIndex);
      }

      int edgeInset = this.expanded ? 1 : 0;
      float fillWidth = Math.max(
         this.panel
                  .getWidth()
               * this.fillAnimation
                  .updateAndGet()
            - 1.0F,
         2.0F
      );
      GuiDrawUtils.fillRect(
         poseStack,
         this.panel
               .getX()
            + this.getHorizontalPadding()
            + edgeInset,
         this.panel
                  .getY()
               + this.componentYOffset
            + 0.5F
            + edgeInset,
         this.panel
               .getX()
            + fillWidth
            - edgeInset,
         this.panel
                  .getY()
               + this.componentYOffset
               + this.getBaseHeight()
            - 0.5F,
         this.getUiModule().colorSetting.getValue()
      );
      if (this.expanded) {
         this.renderOptions(poseStack, mouseX, mouseY);
         if (UIModule.INSTANCE.lineSetting.getValue()) {
            GuiDrawUtils.drawRectOutline(
               poseStack,
               this.panel
                     .getX()
                  + this.getHorizontalPadding(),
               this.panel
                        .getY()
                     + this.componentYOffset
                  + 0.5F,
               this.panel
                     .getX()
                  + this.panel
                     .getWidth()
                  - (2),
               this.panel
                        .getY()
                     + this.componentYOffset
                     + this.getHeight()
                  - 1.5F,
               this.getUiModule().colorSetting.getValue()
            );
         }
      }

      String settingName = this.setting.getName();
      String valueName = EnumJsonConverter.getName(this.setting.getValue());

      String label = settingName + ": " + valueName;
      this.renderWithTextScroll(
         poseStack,
         label,
         () -> FontRenderer.INSTANCE
            .drawWithShadow(
               poseStack,
               label,
               this.panel
                     .getX()
                  + (4),
               this.panel
                     .getY()
                  + this.getTextYOffset()
                  - this.getHoverAnimationValue()
                  + this.componentYOffset,
               this.getUiModule()
                  .textColorSetting
                  .getValue()
            )
      );
      // Option offsets were synchronized before drawing.
   }

   boolean refinedRow() {
      return this.panel.isDocked() || this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel
         && this.getUiModule().styleSetting.getValue() == UIModule.StyleChoice.SCHIZO;
   }

   private void refreshSelection() {
      this.selectedIndex = EnumDropdownGeometry.selectedIndex(this.selectableValues, this.setting.getValue());
   }

   private float sampleSelectionOffset() {
      if (this.selectedIndex < 0 || this.selectionIndexAnimation.targetValue < 0) {
         this.selectionIndexAnimation.setValue(this.selectedIndex);
      } else {
         this.selectionIndexAnimation.setTarget(this.selectedIndex);
      }
      return EnumDropdownGeometry.selectionOffset(this.selectionIndexAnimation.updateAndGet(),
         this.selectableValueCount, this.getBaseHeight());
   }

   private void refreshOptionOffsets() {
      int rowHeight = this.getBaseHeight();
      if (rowHeight == this.optionRowHeight) return;
      this.optionRowHeight = rowHeight;
      for (int i = 0; i < this.optionRows.size(); i++) {
         this.optionRows.get(i).setYOffset(EnumDropdownGeometry.offset(i, rowHeight));
      }
   }

   private void renderRefinedRow(PoseStack pose, double mouseX, double mouseY) {
      float x = this.panel.getX(), y = this.panel.getY() + this.componentYOffset;
      float w = this.panel.getWidth(), h = this.getBaseHeight();
      Color accent = this.getUiModule().colorSetting.getValue();
      FontRenderer font = FontRenderer.INSTANCE;
      float textWidth = Math.max(0F, w - 33F);
      float textY = y + this.getTextYOffset();
      Color textColor = this.getUiModule().textColorSetting.getValue();
      String name = this.setting.getName() + ":";
      float nameWidth = StudioControlStyle.measureTextOrNaN(name);
      float valueBudget = EnumDropdownGeometry.valueBudget(textWidth, nameWidth);
      String fullValue = EnumJsonConverter.getName(this.setting.getValue());
      String value = StudioControlStyle.fitText(fullValue, valueBudget);
      float valueWidth = value.isEmpty() ? 0F : StudioControlStyle.measureTextOrNaN(value);
      // A transient invalid measurement cannot establish safe text alignment.
      if (!Float.isFinite(valueWidth) || valueWidth > valueBudget) {
         value = "";
         valueWidth = 0F;
      }
      String label = StudioControlStyle.fitText(name,
         EnumDropdownGeometry.labelWidth(textWidth, valueWidth));
      this.renderWithLabelTooltip(pose, mouseX, mouseY,
         SettingTooltipText.truncatedPair(name, label, fullValue, value));
      float hover = StudioControlGeometry.clampProgress(this.getHoverAnimationValue());
      StudioControlStyle.softRect(pose, x + 5, y + 1, w - 10, h - 2,
         dev.schizo.client.render.ColorUtils.withAlphaArgb(Color.WHITE, Math.round(12 + 18 * hover)));
      if (!label.isEmpty()) font.drawWithoutShadow(pose, label, x + 9, textY, textColor);
      if (!value.isEmpty()) font.drawWithoutShadow(pose, value,
         x + 9 + Math.max(0F, textWidth - valueWidth), textY, textColor);
      String arrow = this.expanded ? "-" : "+";
      font.drawWithoutShadow(pose, arrow, x + w - 9 - font.getWidth(arrow), y + this.getTextYOffset(), accent);
      if (this.expanded) {
         float offset = this.sampleSelectionOffset();
         if (this.selectedIndex >= 0) {
            StudioControlStyle.softRect(pose, x + 7, y + h + offset + 1, w - 14, h - 2,
               dev.schizo.client.render.ColorUtils.withAlphaArgb(accent, 60));
            GuiDrawUtils.fillRect(pose, x + 7, y + h + offset + 3, x + 9, y + 2 * h + offset - 3, accent);
         }
         this.renderOptions(pose, mouseX, mouseY);
      } else {
         this.selectionIndexAnimation.setValue(this.selectedIndex);
      }
   }

   /** The category panel already clips the animated module body; avoid submitting invisible option text. */
   private void renderOptions(PoseStack pose, double mouseX, double mouseY) {
      if (this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel
         && this.parentCloseState instanceof ModuleComponent module) {
         int clipTop = Math.max(this.panel.getHeaderHeight(), module.getYOffset() + module.getBaseHeight());
         int clipBottom = Math.min(this.panel.getVisibleHeight(), module.getYOffset() + module.getHeight());
         int rowHeight = this.getBaseHeight();
         for (EnumOptionRow<E> row : this.optionRows) {
            if (EnumDropdownGeometry.optionOutsideClip(this.componentYOffset, row.getYOffset(),
               rowHeight, clipTop, clipBottom)) {
               row.resetClippedHover();
               continue;
            }
            row.render(pose, mouseX, mouseY);
         }
      } else {
         for (EnumOptionRow<E> row : this.optionRows) row.render(pose, mouseX, mouseY);
      }
   }

   public boolean isExpanded() {
      return this.expanded;
   }

   boolean hitRow(double mouseX, double mouseY, int offset) {
      float clipTop = this.panel.getY() + this.panel.getHeaderHeight();
      float clipBottom = this.panel.getY() + this.panel.getVisibleHeight();
      if (this.parentCloseState instanceof ModuleComponent module) {
         clipTop = Math.max(clipTop, this.panel.getY() + module.getYOffset() + module.getBaseHeight());
         clipBottom = Math.min(clipBottom, this.panel.getY() + module.getYOffset() + module.getHeight());
      }
      return EnumDropdownGeometry.hit(mouseX, mouseY, this.getX(), this.panel.getWidth(),
         this.getY() + offset, this.getBaseHeight(), clipTop, clipBottom);
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return this.hitRow(mouseX, mouseY, 0);
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return;
      this.refreshOptionOffsets();
      if (this.isMouseOver(mouseX, mouseY)) {
         super.mouseClicked(mouseX, mouseY, button);
         if (EnumDropdownGeometry.expandHeader(button, this.refinedRow(), mouseX - this.getX(), this.panel.getWidth())) {
            this.expanded = !this.expanded;
            this.refreshSelection();
            this.selectionIndexAnimation.setValue(this.selectedIndex);
            this.getPanel().updateLayout();
         } else if (button == 0) {
            E next = this.nextValue();
            if (next != this.setting.getValue() && !ExperimentalFeatures.isEnumConstantHidden(next)) this.setting.setValue(next);
            this.refreshSelection();
         }
         return;
      }
      if (this.expanded && button == 0) {
         for (EnumOptionRow<E> row : this.optionRows) {
            if (row.isMouseOver(mouseX, mouseY)) {
               row.mouseClicked(mouseX, mouseY, button);
               break;
            }
         }
      }
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      this.expanded = false;
   }

   @Override
   public void update(double mouseX, double mouseY) {
      if (!this.isUnavailable()) this.refreshOptionOffsets();
   }

   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      if (action == KeyboardSettingControl.Action.SECONDARY) {
         this.expanded = !this.expanded;
         this.refreshSelection();
         this.selectionIndexAnimation.setValue(this.selectedIndex);
         this.panel.updateLayout();
         return true;
      }
      int direction = action == KeyboardSettingControl.Action.DECREASE ? -1 : 1;
      int count = this.selectableValues.size();
      if (count == 0) return true;
      int index = this.selectableValues.indexOf(this.setting.getValue());
      for (int step = 0; step < count; step++) {
         index = index < 0 ? (direction < 0 ? count - 1 : 0) : Math.floorMod(index + direction, count);
         E next = this.selectableValues.get(index);
         if (!ExperimentalFeatures.isEnumConstantHidden(next)) {
            if (next != this.setting.getValue()) this.setting.setValue(next);
            this.refreshSelection();
            break;
         }
      }
      return true;
   }
}
