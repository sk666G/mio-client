/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.gui.CursorType;
import dev.schizo.client.utils.ElapsedTimer;
import dev.schizo.client.ClientContext;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.render.ColorUtils;
import org.lwjgl.glfw.GLFW;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.render.FontRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import net.minecraft.util.Mth;
public class NumericSettingComponent<N extends Number> extends SettingComponent<N> implements KeyboardSettingControl {
   private Number displayedNumber;
   private String displayedNumberText = "";
   private final FloatAnimation sliderFillAnimation = new FloatAnimation();
   private boolean sliderInitialized;
   private final ElapsedTimer cursorBlinkTimer = new ElapsedTimer();
   private int sliderX;
   private int sliderY;
   private boolean dragging;
   private final CapturedSettingValue<N> dragValue = new CapturedSettingValue<>();
   private boolean cursorVisible = false;
   private LegacyTextDraft draft;
   private float editScroll;
   private final TextEditorGeometry.PrefixWidths prefixWidths = new TextEditorGeometry.PrefixWidths();
   private boolean selecting;
   private double lastSelectionX = Double.NaN;
   private String inputError="";

   @Override protected boolean canSkipClippedRender() {
      return this.getClass() == NumericSettingComponent.class && !this.dragging && !this.selecting && !this.editing;
   }

   @Override protected void resetClippedHover() {
      super.resetClippedHover();
      this.sliderInitialized = false;
   }

   private String getBlinkingCursor() {
      if (this.cursorBlinkTimer
         .hasElapsed(500L)) {
         this.cursorVisible = !this.cursorVisible;
         this.cursorBlinkTimer.reset();
      }

      return this.cursorVisible
            && this.editing
         ? "_"
         : "";
   }

   private static boolean modifier(int left, int right) {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
   }

   private void resetBlink() {
      this.cursorVisible = true;
      this.cursorBlinkTimer.reset();
   }

   private void beginEditing() {
      if (this.editing && this.draft != null) return;
      this.getClickGui().setEditingSetting(this);
      this.editing = true;
      this.dragging = false;
      this.dragValue.clear();
      this.selecting = false;
      this.lastSelectionX = Double.NaN;
      this.inputError = "";
      this.draft = new LegacyTextDraft(this.setting.getValue().toString());
      this.draft.selectAll();
      this.editScroll = 0;
      this.resetBlink();
   }

   private void insertText(String input) {
      if (this.draft == null || input == null || input.isEmpty()) return;
      if (NumericControlInput.insertDraft(this.draft, input)) {
         this.inputError = "";
         this.resetBlink();
      } else {
         this.inputError = "Invalid numeric input.";
      }
   }

   private void preparePrefixWidths(FontRenderer font) {
      this.prefixWidths.begin(this.draft.text(),
         font.isCustomRendererAvailable() ? font.measurementIdentity() : null);
   }

   private void moveCaret(double mouseX, boolean extend) {
      if (this.draft == null || !Double.isFinite(mouseX)) return;
      float left = this.panel.getX() + 5;
      float width = Math.max(0, this.panel.getWidth() - 10);
      FontRenderer font = FontRenderer.INSTANCE;
      this.preparePrefixWidths(font);
      float caret = this.prefixWidths.width(this.draft.caret(), font::getWidth);
      float total = this.prefixWidths.width(this.draft.text().length(), font::getWidth);
      this.editScroll = TextEditorGeometry.scroll(this.editScroll, caret, total, Math.max(0, width - 1));
      int offset = TextEditorGeometry.caretAt(this.draft.text(), mouseX - left + this.editScroll,
         font::getWidth, -1);
      if (offset < 0) return;
      this.draft.moveTo(offset, extend);
      this.resetBlink();
   }

   @Override
   public void keyPressed(int keyCode) {
      if (this.isUnavailable() || !this.editing || this.draft == null || !this.parentCloseState.isOpen()) return;
      boolean ctrl = modifier(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL);
      boolean shift = modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
      switch (keyCode) {
         case GLFW.GLFW_KEY_A -> { if (ctrl) this.draft.selectAll(); }
         case GLFW.GLFW_KEY_C -> {
            if (ctrl && !DraftClipboard.copySelection(this.draft, false, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard))
               this.inputError = "Clipboard unavailable.";
         }
         case GLFW.GLFW_KEY_X -> {
            if (ctrl && this.draft.hasSelection()) {
               this.inputError = DraftClipboard.copySelection(this.draft, true, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard)
                  ? "" : "Clipboard unavailable. Selection retained.";
            }
         }
         case GLFW.GLFW_KEY_V -> {
            if (ctrl && !DraftClipboard.paste(ClientAccess.schizoMinecraft.keyboardHandler::getClipboard, this::insertText))
               this.inputError = "Clipboard unavailable.";
         }
         case GLFW.GLFW_KEY_ESCAPE -> {
            ClientContext.getClickGui().suppressEscapeClose();
            this.cancelInput();
         }
         case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> this.commitEditedValue();
         case GLFW.GLFW_KEY_BACKSPACE -> { this.draft.backspace(); this.inputError = ""; }
         case GLFW.GLFW_KEY_DELETE -> { this.draft.delete(); this.inputError = ""; }
         case GLFW.GLFW_KEY_HOME -> this.draft.home(shift);
         case GLFW.GLFW_KEY_END -> this.draft.end(shift);
         case GLFW.GLFW_KEY_LEFT -> this.draft.left(shift);
         case GLFW.GLFW_KEY_RIGHT -> this.draft.right(shift);
         default -> { return; }
      }
      this.resetBlink();
   }

   public NumericSettingComponent(Panel panel, CloseState parentCloseState, NumberSetting<N> setting) {
      super(panel, parentCloseState, setting);
      this.numberSetting = setting;
   }

   private String currentNumberText() {
      Number current = this.setting.getValue();
      if (!current.equals(this.displayedNumber)) {
         this.displayedNumber = current;
         this.displayedNumberText = NumericControlInput.display(current);
      }
      return this.displayedNumberText;
   }

   private final NumberSetting<N> numberSetting;

   private boolean refinedSlider() {
      return !this.panel.isDocked() && this.panel instanceof dev.schizo.client.gui.panels.ModuleCategoryPanel
         && this.getUiModule().styleSetting.getValue() == dev.schizo.client.modules.client.UIModule.StyleChoice.SCHIZO;
   }

   private int trackInset() { return this.panel.isDocked() ? 9 : this.refinedSlider() ? 6 : 0; }
   private int trackWidth() { return this.panel.getWidth() - (this.trackInset() == 0 ? 2 : 2 * this.trackInset()); }

   private void applyPointer(double mouseX) {
      if (!this.dragValue.matches(this.setting.getValue())) {
         this.dragging = false;
         this.dragValue.clear();
         this.inputError = "Value changed externally. Drag again to edit the current value.";
         return;
      }
      double proposed = NumericControlInput.slider(mouseX, this.panel.getX() + this.trackInset(), this.trackWidth(),
         this.setting.getMinimumValue().doubleValue(), this.setting.getMaximumValue().doubleValue(), this.setting.getValue() instanceof Integer);
      if (Double.isFinite(proposed) && NumericControlInput.changesValue(proposed, this.setting.getValue())) {
         this.numberSetting.setNumber(proposed);
         this.dragValue.advance(this.setting.getValue());
      }
   }

   private void commitEditedValue() {
      if (this.draft == null) return;
      if (!this.draft.matchesLive(this.setting.getValue().toString())) {
         this.inputError = "Value changed externally. Escape and reopen to edit the current value.";
         return;
      }
      if (!this.draft.changed()) {
         this.cancelInput();
         return;
      }
      Double value = NumericControlInput.parseForStorage(this.draft.text(), setting.getMinimumValue(),
         setting.getMaximumValue(), setting.getValue());
      if (value == null) {
         this.inputError = setting.getValue() instanceof Integer ? "Enter a whole number inside the allowed range." : "Enter a finite number inside the allowed range.";
         return;
      }
      try {
         if (NumericControlInput.changesValue(value, this.setting.getValue())) this.numberSetting.setNumber(value);
         this.cancelInput();
      } catch (IllegalArgumentException rejected) {
         this.inputError = "Value rejected by the setting.";
      }
   }

   private void renderDraft(PoseStack pose) {
      FontRenderer font = FontRenderer.INSTANCE;
      float left = this.panel.getX() + 5, top = this.panel.getY() + this.yOffset;
      int width = Math.max(0, this.panel.getWidth() - 10), height = this.getHeight();
      if (width <= 0 || height <= 0) return;
      Color accent = this.getUiModule().colorSetting.getValue();
      Color textColor = this.getUiModule().textColorSetting.getValue();
      String value = this.draft.text();
      this.preparePrefixWidths(font);
      float caret = this.prefixWidths.width(this.draft.caret(), font::getWidth);
      float total = this.prefixWidths.width(value.length(), font::getWidth);
      this.editScroll = TextEditorGeometry.scroll(this.editScroll, caret, total, Math.max(0, width - 1));
      GuiDrawUtils.drawRectOutline(pose, left - 2, top + 1, left + width + 1, top + height - 2,
         this.inputError.isEmpty() ? accent : Color.ORANGE);
      if (!this.inputError.isEmpty()) this.getClickGui().setTooltipText(this.inputError);
      GuiDrawUtils.flush();
      ScissorStack.pushIntersection((int)left, (int)top, width, height);
      try {
         float textX = left - this.editScroll;
         if (this.draft.hasSelection()) {
            float start = this.prefixWidths.width(this.draft.selectionStart(), font::getWidth);
            float end = this.prefixWidths.width(this.draft.selectionEnd(), font::getWidth);
            GuiDrawUtils.fillRect(pose, textX + start, top + 2, textX + end, top + height - 2,
               ColorUtils.withAlphaArgb(accent, 115));
            GuiDrawUtils.flush();
         }
         font.drawWithoutShadow(pose, value, textX, top + this.getTextYOffset(), textColor);
         if (!this.getBlinkingCursor().isEmpty()) {
            GuiDrawUtils.flush();
            GuiDrawUtils.fillRect(pose, textX + caret, top + 2, textX + caret + 1, top + height - 2, textColor);
         }
      } finally {
         try { GuiDrawUtils.flush(); }
         finally { ScissorStack.pop(); }
      }
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.isUnavailable()) {
         if (this.editing
            && this.getClickGui()
                  .getEditingSetting()
               == this) {
            this.getClickGui()
               .setEditingSetting(null);
         }

         this.editing = false;
         this.dragging=false;
         this.dragValue.clear();
         this.inputError="";
         return;
      }

      boolean refined = this.panel.isDocked() || this.refinedSlider();
      if (this.editing && this.draft != null) {
         this.renderNumericHover(poseStack, mouseX, mouseY, null);
         this.renderDraft(poseStack);
         return;
      }
      if (!refined) this.renderNumericHover(poseStack, mouseX, mouseY, null);

      float fillProgress = StudioControlGeometry.clampProgress(this.sliderFillAnimation.getValue());
      if (!refined) {
      GuiDrawUtils.fillRect(
         poseStack,
         this.sliderX
            + this.getHorizontalPadding(),
         this.sliderY
            + 0.5F,
         (int)(
            this.sliderX
               + Mth.clamp(
                  fillProgress * Math.max(0, this.trackWidth()),
                  0.0F,
                  this.panel
                        .getWidth()
                     - (3)
               )
               + 2.0F
         ),
         this.sliderY
               + this.getHeight()
            - 0.5F,
         this.getUiModule().colorSetting.getValue()
      );
      }
      boolean boundaryLabel = this.setting.shouldDisplayBoundaryLabel();
      String valueText = boundaryLabel
         ? this.setting.getBoundaryLabel()
         : this.currentNumberText() + this.numberSetting.getUnit();
      String displayText = this.setting.getName() + ": " + valueText;
      String measuredText = displayText;
      String drawnText = displayText;

      if (refined) {
         float x = this.panel.getX(), y = this.panel.getY() + this.yOffset;
         float w = this.panel.getWidth(), h = this.getHeight();
         Color accent = this.getUiModule().colorSetting.getValue();
         int inset = this.trackInset();
         float trackWidth = Math.max(1, this.trackWidth());
         float p = fillProgress;
         FontRenderer font = FontRenderer.INSTANCE;
         float textY = y + Math.max(0, this.getTextYOffset() - 2);
         Color textColor = this.getUiModule().textColorSetting.getValue();
         String name = this.setting.getName();
         float nameWidth = boundaryLabel ? StudioControlStyle.measureTextOrNaN(name) : 0F;
         float valueBudget = NumericControlInput.valueBudget(trackWidth, nameWidth, boundaryLabel);
         String fittedValue = StudioControlStyle.fitText(valueText, valueBudget);
         float valueWidth = fittedValue.isEmpty() ? 0F : StudioControlStyle.measureTextOrNaN(fittedValue);
         // Invalid measurements cannot justify right alignment or a shared row.
         if (!Float.isFinite(valueWidth) || valueWidth > valueBudget) {
            fittedValue = "";
            valueWidth = 0F;
         }
         float labelWidth = NumericControlInput.labelWidth(trackWidth, valueWidth);
         String fittedLabel = StudioControlStyle.fitText(name, labelWidth);
         String fullLabel = SettingTooltipText.numericPair(name, fittedLabel, valueText, fittedValue,
            !this.dragging && !this.selecting && !this.editing);
         this.renderNumericHover(poseStack, mouseX, mouseY, fullLabel);
         float hover = StudioControlGeometry.clampProgress(this.getHoverAnimationValue());
         StudioControlStyle.softRect(poseStack, x + 5, y + 1, w - 10, h - 2,
            dev.schizo.client.render.ColorUtils.withAlphaArgb(Color.WHITE, Math.round(9 + 14 * hover)));
         if (h >= 11) StudioControlStyle.slider(poseStack, x + inset, y + h - 3, trackWidth, p, accent);
         if (!fittedLabel.isEmpty()) font.drawWithoutShadow(poseStack, fittedLabel, x + inset, textY, textColor);
         if (!fittedValue.isEmpty()) font.drawWithoutShadow(poseStack, fittedValue,
            x + inset + Math.max(0F, trackWidth - valueWidth), textY, textColor);
         return;
      }

      this.renderWithTextScroll(
         poseStack,
         measuredText,
         () -> FontRenderer.INSTANCE
            .drawWithShadow(
               poseStack,
               drawnText,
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

   /** Sample hover once, retaining validation errors ahead of explanatory labels. */
   private void renderNumericHover(PoseStack poseStack, double mouseX, double mouseY, String fullLabel) {
      this.renderWithLabelTooltip(poseStack, mouseX, mouseY, fullLabel);
      if (this.hovered && !this.inputError.isEmpty() && this.getClickGui() != null) {
         this.getClickGui().setTooltipText(this.inputError);
      }
      if (this.hovered && this.editing) ClientScreen.cursor = CursorType.INPUT;
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         this.editing = false;
         return;
      }
      if (!this.isMouseOver(mouseX, mouseY) || !this.parentCloseState.isOpen()) return;
      super.mouseClicked(mouseX, mouseY, button);
      if (this.editing && this.draft != null) {
         if (button == 0) {
            this.moveCaret(mouseX, modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT));
            this.selecting = true;
            this.lastSelectionX = mouseX;
         } else if (button == 1) {
            this.commitEditedValue();
         }
         return;
      }
      if (button == 0) {
         if (this.dragging) return;
         this.dragging = true;
         this.inputError = "";
         this.dragValue.begin(this.setting.getValue());
         this.applyPointer(mouseX);
         this.snapSliderToStoredValue();
      }

      if (button == 1) this.beginEditing();
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return super.isMouseOver(mouseX, mouseY) || this.dragging || this.selecting;
   }

   @Override
   public void update(double mouseX, double mouseY) {
      if (this.isUnavailable()) {
         this.dragging = false;
         this.dragValue.clear();
         this.selecting = false;
         this.sliderInitialized = false;
         return;
      }
      if (this.selecting && this.editing && this.draft != null
         && TextEditorGeometry.validPointer(mouseX, mouseY)
         && (mouseX != this.lastSelectionX || mouseX < this.panel.getX() + 5
            || mouseX > this.panel.getX() + this.panel.getWidth() - 5)) {
         this.lastSelectionX = mouseX;
         this.moveCaret(mouseX, true);
      }

      this.sliderY = this.panel
            .getY()
         + this.yOffset;
      this.sliderX = this.panel.getX() + this.trackInset();
      double sliderWidth = this.trackWidth();
      double minimumValue = (this.setting
            .getMinimumValue())
         .doubleValue();
      double maximumValue = (this.setting
            .getMaximumValue())
         .doubleValue();
      if (sliderWidth <= 0 || !Double.isFinite(maximumValue - minimumValue) || maximumValue <= minimumValue) {
         this.dragging = false;
         this.dragValue.clear();
         this.sliderFillAnimation.setValue(0.0F);
         this.sliderInitialized = false;
         return;
      }
      if (this.dragging && TextEditorGeometry.validPointer(mouseX, mouseY)) {
         this.applyPointer(mouseX);
      }

      float target = StudioControlGeometry.fraction(this.setting.getValue().doubleValue(), minimumValue, maximumValue);
      if (!this.sliderInitialized || this.dragging) {
         this.sliderFillAnimation.setValue(target);
         this.sliderInitialized = true;
      } else if (this.sliderFillAnimation.needsTimedTarget(target)) {
         this.sliderFillAnimation.setTarget(target, dev.schizo.client.gui.UiMotionPolicy.durationMillis(110L,
            this.getUiModule().getAnimationSpeed()));
      }
   }

   private void snapSliderToStoredValue() {
      float target = StudioControlGeometry.fraction(this.setting.getValue().doubleValue(),
         this.setting.getMinimumValue().doubleValue(), this.setting.getMaximumValue().doubleValue());
      this.sliderFillAnimation.setValue(target);
      this.sliderInitialized = true;
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      this.sliderInitialized = false;
      this.dragging=false;
      this.dragValue.clear();
      this.selecting=false;
      this.lastSelectionX=Double.NaN;
      this.draft = null;
      this.prefixWidths.clear();
      this.editScroll = 0;
      this.inputError="";
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      if (button != 0) return;
      if (this.selecting) {
         if (this.editing && this.draft != null && !this.isUnavailable()
            && this.parentCloseState.isOpen()
            && TextEditorGeometry.shouldSampleRelease(mouseX, mouseY, this.lastSelectionX)) {
            this.moveCaret(mouseX, true);
         }
         this.selecting = false;
         this.lastSelectionX = Double.NaN;
         return;
      }
      boolean wasDragging = this.dragging;
      this.dragging = false;
      try {
         if (wasDragging && !this.isUnavailable() && this.parentCloseState.isOpen()) {
            if (TextEditorGeometry.validPointer(mouseX, mouseY)) this.applyPointer(mouseX);
            this.snapSliderToStoredValue();
         }
      } finally {
         this.dragValue.clear();
      }
   }

   @Override public void textTyped(String text) {
      if (!this.isUnavailable() && this.editing && this.parentCloseState.isOpen()) this.insertText(text);
   }
   @Override public void charTyped(char character) { this.textTyped(String.valueOf(character)); }

   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      if (action == KeyboardSettingControl.Action.ACTIVATE) {
         this.beginEditing();
         return true;
      }
      if (action == KeyboardSettingControl.Action.SECONDARY || this.editing || this.dragging) return false;
      double next = NumericControlInput.keyboardStepForStorage(this.setting.getValue(),
         this.setting.getMinimumValue(), this.setting.getMaximumValue(),
         action == KeyboardSettingControl.Action.INCREASE);
      if (!Double.isFinite(next)) return false;
      if (NumericControlInput.changesValue(next, this.setting.getValue())) this.numberSetting.setNumber(next);
      return true;
   }
}
