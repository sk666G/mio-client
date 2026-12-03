/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.gui.CursorType;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.StringSetting;
import java.awt.Color;
import org.lwjgl.glfw.GLFW;

public class StringSettingComponent extends SettingComponent<String> implements KeyboardSettingControl {
   private static final Color SURFACE = new Color(24, 24, 27, 245);
   private static final Color EDGE = new Color(66, 66, 70, 235);
   private LegacyTextDraft draft;
   private String editError = "";
   private float scroll;
   private long blinkStarted;
   private boolean selecting;
   private double lastSelectionX = Double.NaN;
   private final TextEditorGeometry.PrefixWidths prefixWidths = new TextEditorGeometry.PrefixWidths();
   private float totalWidth, caretWidth, startWidth, endWidth;

   public StringSettingComponent(Panel panel, CloseState closeState, Setting<String> setting) {
      super(panel, closeState, (StringSetting)setting);
   }

   public String getCursorMarker() {
      return (System.nanoTime() - this.blinkStarted) / 500_000_000L % 2 == 0 ? "_" : "";
   }

   private void resetBlink() { this.blinkStarted = System.nanoTime(); }

   private static boolean modifier(int left, int right) {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
   }

   @Override
   public void keyPressed(int key) {
      if (this.isUnavailable() || !this.editing || this.draft == null) return;
      boolean ctrl = modifier(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL);
      boolean shift = modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
      switch (key) {
         case GLFW.GLFW_KEY_A -> { if (ctrl) this.draft.selectAll(); }
         case GLFW.GLFW_KEY_C -> {
            if (ctrl && !DraftClipboard.copySelection(this.draft, false, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard))
               this.editError = "Clipboard unavailable.";
         }
         case GLFW.GLFW_KEY_X -> {
            if (ctrl && this.draft.hasSelection()) {
               this.editError = DraftClipboard.copySelection(this.draft, true, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard)
                  ? "" : "Clipboard unavailable. Selection retained.";
            }
         }
         case GLFW.GLFW_KEY_V -> {
            if (ctrl && !DraftClipboard.paste(ClientAccess.schizoMinecraft.keyboardHandler::getClipboard, this::insertText))
               this.editError = "Clipboard unavailable.";
         }
         case GLFW.GLFW_KEY_ESCAPE -> {
            ClientContext.getClickGui().suppressEscapeClose();
            this.cancelInput();
         }
         case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> this.commitDraft();
         case GLFW.GLFW_KEY_BACKSPACE -> {
            if (ctrl) this.draft.backspaceWord(); else this.draft.backspace();
            this.editError = "";
         }
         case GLFW.GLFW_KEY_DELETE -> {
            if (ctrl) this.draft.deleteWord(); else this.draft.delete();
            this.editError = "";
         }
         case GLFW.GLFW_KEY_HOME -> this.draft.home(shift);
         case GLFW.GLFW_KEY_END -> this.draft.end(shift);
         case GLFW.GLFW_KEY_RIGHT -> {
            if (ctrl) this.draft.wordRight(shift); else this.draft.right(shift);
         }
         case GLFW.GLFW_KEY_LEFT -> {
            if (ctrl) this.draft.wordLeft(shift); else this.draft.left(shift);
         }
         default -> { return; }
      }
      this.resetBlink();
   }

   private void commitDraft() {
      if (!this.draft.matchesLive(this.setting.getValue())) {
         this.editError = "Value changed externally. Escape and reopen to edit the current value.";
         return;
      }
      try {
         if (this.draft.changed()) this.setting.setValue(this.draft.text());
         this.cancelInput();
      } catch (IllegalArgumentException rejected) {
         this.editError = "Setting rejected this value.";
      }
   }

   public String getText() {
      return this.editing && this.draft != null ? this.draft.text() : this.setting.getValue();
   }

   public void beginEditing() {
      if (!this.editing && !this.isUnavailable()) {
         this.getClickGui().setEditingSetting(this);
         this.draft = new LegacyTextDraft(this.setting.getValue());
         this.editing = true;
         this.editError = "";
         this.scroll = 0;
         this.resetBlink();
      }
   }

   private float textLeft() { return this.panel.getX() + 6; }
   private float availableWidth() { return Math.max(0, this.panel.getWidth() - 13); }

   private void measureDraft() {
      FontRenderer font = FontRenderer.INSTANCE;
      String text = this.draft.text();
      // Vanilla font identity can survive resource reloads; reuse only a stable atlas token.
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      this.prefixWidths.begin(text, identity);
      this.totalWidth = this.prefixWidths.width(text.length(), font::getWidth);
      this.caretWidth = this.prefixWidths.width(this.draft.caret(), font::getWidth);
      this.startWidth = this.prefixWidths.width(this.draft.selectionStart(), font::getWidth);
      this.endWidth = this.prefixWidths.width(this.draft.selectionEnd(), font::getWidth);
      this.scroll = TextEditorGeometry.scroll(this.scroll, this.caretWidth, this.totalWidth, this.availableWidth());
   }

   private void moveCaret(double mouseX, boolean extend) {
      this.measureDraft();
      int caret = TextEditorGeometry.caretAt(this.draft.text(), mouseX - this.textLeft() + this.scroll,
         FontRenderer.INSTANCE::getWidth, -1);
      // A failed measurement must preserve both caret and selection anchor.
      if (caret < 0) return;
      this.draft.moveTo(caret, extend);
      this.resetBlink();
   }

   @Override
   protected boolean canSkipClippedRender() {
      return this.getClass() == StringSettingComponent.class && !this.editing && !this.selecting;
   }

   @Override
   public void render(PoseStack pose, double mouseX, double mouseY) {
      if (this.isUnavailable()) return;
      boolean editingDraft = this.editing && this.draft != null;
      String fittedLabel = null;
      String fullName = null;
      if (!editingDraft) {
         String name = this.setting.getName();
         String prefix = name + ":";
         fittedLabel = StudioControlStyle.fitText(prefix + " " + this.setting.getValue(), this.availableWidth());
         fullName = SettingTooltipText.collapsedTextName(name, prefix, fittedLabel, !this.editing && !this.selecting);
      }
      this.renderWithLabelTooltip(pose, mouseX, mouseY, fullName);
      if (this.hovered || this.selecting) ClientScreen.cursor = CursorType.INPUT;
      float left = this.panel.getX() + 3, top = this.panel.getY() + this.yOffset;
      float right = this.panel.getX() + this.panel.getWidth() - 3;
      float height = this.getHeight();
      Color accent = this.getUiModule().colorSetting.getValue();
      StudioControlStyle.softRect(pose, left, top + 1, right - left, height - 2, SURFACE);
      GuiDrawUtils.drawRectOutline(pose, left, top + 1, right - 1, top + height - 2,
         this.editing ? this.editError.isEmpty() ? accent : Color.ORANGE : EDGE);
      FontRenderer font = FontRenderer.INSTANCE;
      Color textColor = this.getUiModule().textColorSetting.getValue();
      if (!editingDraft) {
         if (!fittedLabel.isEmpty()) {
            font.drawWithoutShadow(pose, fittedLabel, this.textLeft(), top + this.getTextYOffset(), textColor);
         }
         return;
      }

      if (!this.editError.isEmpty()) this.getClickGui().setTooltipText(this.editError);
      this.measureDraft();
      GuiDrawUtils.flush();
      ScissorStack.pushIntersection((int)this.textLeft(), (int)top, Math.max(0, (int)this.availableWidth() + 1), (int)height);
      try {
         float textX = this.textLeft() - this.scroll;
         if (this.draft.hasSelection()) {
            GuiDrawUtils.fillRect(pose, textX + Math.min(this.startWidth, this.endWidth), top + 2,
               textX + Math.max(this.startWidth, this.endWidth), top + height - 2,
               ColorUtils.withAlpha(accent, 115));
            GuiDrawUtils.flush();
         }
         font.drawWithoutShadow(pose, this.draft.text(), textX, top + this.getTextYOffset(), textColor);
         if (!this.getCursorMarker().isEmpty()) {
            GuiDrawUtils.flush();
            GuiDrawUtils.fillRect(pose, textX + this.caretWidth, top + 2,
               textX + this.caretWidth + 1, top + height - 2, textColor);
         }
      } finally {
         try { GuiDrawUtils.flush(); }
         finally { ScissorStack.pop(); }
      }
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return;
      if (!this.isMouseOver(mouseX, mouseY) || button != 0) return;
      super.mouseClicked(mouseX, mouseY, button);
      boolean wasEditing = this.editing;
      this.beginEditing();
      if (this.draft == null) return;
      if (wasEditing) this.moveCaret(mouseX, modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT));
      else {
         // The collapsed row includes a label, so do not interpret its coordinates as editable text.
         this.measureDraft();
      }
      this.selecting = wasEditing;
      this.lastSelectionX = mouseX;
   }

   @Override
   public void update(double mouseX, double mouseY) {
      if (this.isUnavailable() || !this.selecting || !this.editing || this.draft == null) return;
      if (!TextEditorGeometry.validPointer(mouseX, mouseY)) return;
      if (mouseX == this.lastSelectionX && mouseX >= this.textLeft() && mouseX <= this.textLeft() + this.availableWidth()) return;
      this.lastSelectionX = mouseX;
      this.moveCaret(mouseX, true);
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      if (button != 0) return;
      boolean wasSelecting = this.selecting;
      this.selecting = false;
      // Release terminates capture; don't advance scrolling selection a second time
      // unless the pointer actually moved since the last sampled position.
      if (wasSelecting && this.editing && this.draft != null && !this.isUnavailable()
         && TextEditorGeometry.shouldSampleRelease(mouseX, mouseY, this.lastSelectionX)) {
         this.moveCaret(mouseX, true);
      }
      this.lastSelectionX = Double.NaN;
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      this.draft = null;
      this.editError = "";
      this.selecting = false;
      this.lastSelectionX = Double.NaN;
      this.prefixWidths.clear();
      this.scroll = 0;
   }

   private void insertText(String text) {
      if (text == null || text.isEmpty() || this.draft == null) return;
      if (this.draft.insertSingleLine(text)) {
         this.editError = "";
         this.resetBlink();
      } else {
         this.editError = "Single-line text only. Clipboard contains unsupported characters.";
      }
   }

   @Override public void textTyped(String text) {
      if (!this.isUnavailable() && this.editing) this.insertText(text);
   }
   @Override public void charTyped(char character) { this.textTyped(String.valueOf(character)); }

   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (action != KeyboardSettingControl.Action.ACTIVATE || this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      this.beginEditing();
      return true;
   }
}
