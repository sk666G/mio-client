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
import dev.schizo.client.gui.ScissorStack;
import org.lwjgl.glfw.GLFW;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.gui.components.ColorActionButton;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.gui.CursorType;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.ColorSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.utils.ClampedInterpolatedFloat;
import dev.schizo.client.utils.ElapsedTimer;
import dev.schizo.client.utils.InterpolatedFloat;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class ColorSettingComponent extends SettingComponent<Color> implements CloseState, KeyboardSettingControl {
   private static final int SLIDER_HEIGHT = 6;
   private static final int CONTROL_GAP = 5;
   private final List<GuiElement> controls = new ArrayList<>(4);
   public final ElapsedTimer invalidPasteTimer = new ElapsedTimer();
   public final ElapsedTimer pasteTimer = new ElapsedTimer();
   public final ElapsedTimer copyTimer = new ElapsedTimer();
   private boolean expanded;
   private boolean draggingSaturationBrightness;
   private boolean draggingHue;
   private boolean draggingAlpha;
   private final CapturedSettingValue<Color> dragColor = new CapturedSettingValue<>();
   private boolean dragConflict;
   private boolean copyFailed;
   private final float[] hsb = new float[3];
   private Color lastStoredColor;
   private String storedHex = "";
   private static final Color HEX_SURFACE = new Color(32, 32, 35, 245);
   private Color hexOriginal;
   private LegacyTextDraft hexDraft;
   private TextEditorGeometry.PrefixWidths hexWidths;
   private float hexScroll;
   private String hexError = "";
   private static final int[] HUE_COLORS = {
      0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
      0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
   };

   private Color storedColor() { return ((ColorSetting)this.setting).getStoredColor(); }

   private void refreshStoredColor() {
      Color stored = this.storedColor();
      if (!stored.equals(this.lastStoredColor)) this.updateHsbFromColor(stored);
   }

   private void commitColor(Color value) {
      if (!value.equals(this.storedColor())) this.setting.setValue(value);
      Color stored = this.storedColor();
      if (!stored.equals(this.lastStoredColor)) {
         this.lastStoredColor = stored;
         this.storedHex = ColorPickerInput.format(stored, this.setting.opaqueColor);
      }
   }

   private void beginHexEdit() {
      this.dragConflict = false;
      this.getClickGui().setEditingSetting(this);
      this.hexOriginal = this.storedColor();
      this.hexDraft = new LegacyTextDraft(ColorPickerInput.format(this.hexOriginal, this.setting.opaqueColor));
      this.hexDraft.selectAll();
      this.hexWidths = new TextEditorGeometry.PrefixWidths();
      this.hexScroll = 0;
      this.hexError = "";
      this.editing = true;
   }

   private static boolean modifier(int left, int right) {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
   }

   private void prepareHexWidths(FontRenderer font) {
      this.hexWidths.begin(this.hexDraft.text(),
         font.isCustomRendererAvailable() ? font.measurementIdentity() : null);
   }

   private void moveHexCaret(double mouseX, boolean extend) {
      if (this.hexDraft == null || !Double.isFinite(mouseX)) return;
      float left = this.panel.getX() + 8;
      float width = Math.max(0, this.panel.getWidth() - 16);
      FontRenderer font = FontRenderer.INSTANCE;
      this.prepareHexWidths(font);
      float caret = this.hexWidths.width(this.hexDraft.caret(), font::getWidth);
      float total = this.hexWidths.width(this.hexDraft.text().length(), font::getWidth);
      this.hexScroll = TextEditorGeometry.scroll(this.hexScroll, caret, total, Math.max(0, width - 1));
      int offset = TextEditorGeometry.caretAt(this.hexDraft.text(), mouseX - left + this.hexScroll,
         FontRenderer.INSTANCE::getWidth, -1);
      if (offset >= 0) this.hexDraft.moveTo(offset, extend);
   }

   private void commitHexEdit() {
      if (this.hexDraft == null || this.hexOriginal == null) return;
      switch (ColorPickerInput.commitDraft(this.hexDraft.text(), this.hexOriginal, this.storedColor(),
         this.setting.opaqueColor, this::commitColor)) {
         case STALE -> this.hexError = "Color changed externally. Escape and reopen.";
         case INVALID -> this.hexError = "Use #RGB, #RRGGBB or #AARRGGBB.";
         case REJECTED -> this.hexError = "Setting rejected this color.";
         case APPLIED -> {
            this.updateHsbFromColor(this.storedColor());
            this.cancelInput();
         }
      }
   }

   private void insertHexText(String text) {
      if (this.hexDraft == null || text == null || text.isEmpty()) return;
      this.hexError = ColorPickerInput.insertDraft(this.hexDraft, text) ? "" : "Invalid hexadecimal color.";
   }
   // Marker animations store fractions rather than pixels, keeping them aligned after resizing.
   protected final InterpolatedFloat saturationMarkerX = new InterpolatedFloat(() -> this.getUiModule().getAnimationSpeed(), true, 110L);
   protected final InterpolatedFloat brightnessMarkerY = new InterpolatedFloat(() -> this.getUiModule().getAnimationSpeed(), true, 110L);
   protected final InterpolatedFloat hueMarkerX = new InterpolatedFloat(() -> this.getUiModule().getAnimationSpeed(), true, 110L);
   protected final InterpolatedFloat alphaMarkerX = new InterpolatedFloat(() -> this.getUiModule().getAnimationSpeed(), true, 110L);
   private final ClampedInterpolatedFloat markerExpansion = new ClampedInterpolatedFloat(() -> this.getUiModule().getAnimationSpeed(), true, 110L);
   private boolean markersInitialized;

   private float markerOffset(InterpolatedFloat animation, float fraction, int size, boolean dragging) {
      float target = StudioControlGeometry.clampProgress(fraction);
      if (!this.markersInitialized || dragging) animation.setValue(target);
      else animation.setTarget(target);
      return ColorPickerInput.markerOffset(animation.updateAndGet(), size);
   }

   public ColorSettingComponent(Panel panel, CloseState parent, Setting<Color> setting) {
      super(panel, parent, (ColorSetting)setting);
      int controlsY = this.yOffset + this.getBaseHeight() + 3 + this.pickerSize() + this.getControlSectionOffset();
      this.controls.add(new CopyControl(controlsY, this));
      this.controls.add(new PasteControl(controlsY, this));
      if (!((ColorSetting)setting).isThemeColor()) {
         this.controls.add(new SyncControl(this));
      }
      this.controls.add(new RainbowControl(this));
   }

   @Override
   public void init() {
      this.updateHsbFromColor(this.storedColor());
      this.markersInitialized = false;
      this.controls.forEach(GuiElement::init);
   }

   @Override
   public boolean isClosed() {
      return this.parentCloseState.isClosed() || !this.expanded;
   }

   private Color getSelectedColor() {
      return this.storedColor();
   }

   @Override
   public int getHeight() {
      if (!this.expanded || this.isUnavailable()) {
         return super.getHeight();
      }
      int toggleRows = this.controls.size() - 2;
      int controlsHeight = this.getBaseHeight() + toggleRows * (this.getBaseHeight() + 3);
      return this.getBaseHeight() + 3 + this.pickerSize() + this.getControlSectionOffset() + controlsHeight;
   }

   @Override
   public void keyPressed(int keyCode) {
      if (this.isUnavailable()) {
         return;
      }
      if (this.editing) {
         if (this.hexDraft == null) return;
         boolean control = modifier(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL);
         boolean shift = modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
         switch (keyCode) {
            case GLFW.GLFW_KEY_ESCAPE -> {
               ClientContext.getClickGui().suppressEscapeClose();
               this.cancelInput();
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> this.commitHexEdit();
            case GLFW.GLFW_KEY_A -> { if (control) { this.hexDraft.selectAll(); this.hexError = ""; } else return; }
            case GLFW.GLFW_KEY_C -> {
               if (control && !DraftClipboard.copySelection(this.hexDraft, false, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard))
                  this.hexError = "Clipboard unavailable.";
            }
            case GLFW.GLFW_KEY_X -> {
               if (control && this.hexDraft.hasSelection()) {
                  this.hexError = DraftClipboard.copySelection(this.hexDraft, true, ClientAccess.schizoMinecraft.keyboardHandler::setClipboard)
                     ? "" : "Clipboard unavailable. Selection retained.";
               }
            }
            case GLFW.GLFW_KEY_V -> {
               if (control && !DraftClipboard.paste(ClientAccess.schizoMinecraft.keyboardHandler::getClipboard, this::insertHexText))
                  this.hexError = "Clipboard unavailable.";
            }
            case GLFW.GLFW_KEY_BACKSPACE -> { this.hexDraft.backspace(); this.hexError = ""; }
            case GLFW.GLFW_KEY_DELETE -> { this.hexDraft.delete(); this.hexError = ""; }
            case GLFW.GLFW_KEY_HOME -> { this.hexDraft.home(shift); this.hexError = ""; }
            case GLFW.GLFW_KEY_END -> { this.hexDraft.end(shift); this.hexError = ""; }
            case GLFW.GLFW_KEY_LEFT -> { this.hexDraft.left(shift); this.hexError = ""; }
            case GLFW.GLFW_KEY_RIGHT -> { this.hexDraft.right(shift); this.hexError = ""; }
            default -> { return; }
         }
         return;
      }
      this.controls.forEach(control -> control.keyPressed(keyCode));
      super.keyPressed(keyCode);
   }

   private float getPickerY() {
      return this.panel.getY() + this.yOffset;
   }

   private float getPickerX() {
      return this.panel.getX();
   }

   private int pickerSize() {
      return Math.max(0, this.panel.getWidth() - 10);
   }

   private int getControlSectionOffset() {
      int hueAndGap = CONTROL_GAP + SLIDER_HEIGHT;
      int alphaAndGap = this.setting.opaqueColor ? 0 : CONTROL_GAP + SLIDER_HEIGHT;
      return hueAndGap + alphaAndGap + CONTROL_GAP + this.getBaseHeight() + CONTROL_GAP;
   }

   private Color getAccentColor() {
      return ColorUtils.withAlpha(this.getUiModule().colorSetting.getValue(), 255);
   }

   private void renderPreviewCheckerboard(PoseStack poses, int x, int y) {
      int size = ColorPickerInput.PREVIEW_SIZE, half = size / 2;
      GuiDrawUtils.fillRect(poses, x, y, x + size, y + size, 0xFFFFFFFF);
      GuiDrawUtils.fillRect(poses, x + half, y, x + size, y + half, 0xFFAAAAAA);
      GuiDrawUtils.fillRect(poses, x, y + half, x + half, y + size, 0xFFAAAAAA);
   }

   private int squareY() {
      return (int)this.getPickerY() + this.getBaseHeight() + 3;
   }

   private int hueY() {
      return this.squareY() + this.pickerSize() + CONTROL_GAP;
   }

   private int alphaY() {
      return this.hueY() + SLIDER_HEIGHT + CONTROL_GAP;
   }

   private int hexY() {
      int lastSliderBottom = this.setting.opaqueColor
         ? this.hueY() + SLIDER_HEIGHT
         : this.alphaY() + SLIDER_HEIGHT;
      return lastSliderBottom + CONTROL_GAP;
   }

   private int controlsY() { return this.hexY() + this.getBaseHeight() + CONTROL_GAP; }

   private void renderAlphaSlider(PoseStack poses, int x, int y, int width, Color color, float alpha) {
      if (width <= 0) return;
      int cell = 4;
      // One opaque base plus one dark tile per column, rather than two tiles per column.
      GuiDrawUtils.fillRect(poses, x, y, x + width, y + SLIDER_HEIGHT, 0xFFFFFFFF);
      for (int left = 0; left < width; left += cell) {
         int top = (left / cell & 1) == 0 ? cell : 0;
         GuiDrawUtils.fillRect(poses, x + left, y + top, x + Math.min(width, left + cell),
            y + Math.min(SLIDER_HEIGHT, top + cell), 0xFF999999);
      }
      int rgb = color.getRGB() & 0x00FFFFFF;
      GuiDrawUtils.fillHorizontalGradient(poses, x, y, width, SLIDER_HEIGHT, rgb | 0xFF000000, rgb);
      float markerX = x + this.markerOffset(this.alphaMarkerX, 1.0F - alpha, width, this.draggingAlpha);
      Color outline = this.draggingAlpha ? Color.WHITE : this.getAccentColor();
      GuiDrawUtils.fillRect(poses, markerX - 1.0F, y - 1.0F, markerX + 2.0F, y + SLIDER_HEIGHT + 1.0F, outline);
      GuiDrawUtils.fillRect(poses, markerX, y, markerX + 1.0F, y + SLIDER_HEIGHT, Color.WHITE);
   }

   private void updateControls(double mouseX, double mouseY) {
      int controlY = this.controlsY();
      for (GuiElement control : this.controls) {
         if (!(control instanceof ColorActionButton)) {
            controlY += this.getBaseHeight() + 3;
         }
         if (control instanceof ModeControl mode) mode.refreshMode();
         control.setYOffset(controlY - this.panel.getY());
         control.update(mouseX, mouseY);
      }
   }

   private boolean hasDragCapture() {
      return this.draggingSaturationBrightness || this.draggingHue || this.draggingAlpha;
   }

   private void clearDragCapture() {
      this.draggingSaturationBrightness = false;
      this.draggingHue = false;
      this.draggingAlpha = false;
      this.dragColor.clear();
   }

   private void commitDragColor(Color value) {
      this.commitColor(value);
      this.dragColor.advance(this.storedColor());
   }

   @Override
   protected boolean canSkipClippedRender() {
      // Active input must retain its lifecycle even while the row is clipped.
      return this.getClass() == ColorSettingComponent.class
         && ColorPickerInput.canCull(this.editing, this.hasDragCapture());
   }

   @Override
   protected void resetClippedHover() {
      super.resetClippedHover();
      this.markersInitialized = false;
      for (GuiElement control : this.controls) {
         if (control instanceof SettingComponent<?> row) row.resetClippedHover();
         else if (control instanceof ColorActionButton action) {
            action.hovered = false;
            action.hoverAnimation.setValue(0F);
         }
      }
   }

   @Override
   public void render(PoseStack poses, double mouseX, double mouseY) {
      if (this.isUnavailable()) {
         this.resetClippedHover();
         return;
      }
      if (!this.expanded) this.markersInitialized = false;
      String name = this.setting.getName();
      String label = StudioControlStyle.fitText(name, this.panel.getWidth() - 22);
      boolean headerHovered = this.isHeaderHovered(mouseX, mouseY) && this.visiblePointer(mouseX, mouseY);
      this.renderWithLabelTooltip(poses, mouseX, mouseY,
         SettingTooltipText.truncatedLabel(name, label, headerHovered));

      this.refreshStoredColor();
      if (this.expanded && this.parentCloseState.isOpen() && this.hasDragCapture()) {
         ClientScreen.cursor = CursorType.POINTER;
         this.applyPointer(mouseX, mouseY);
      }
      FontRenderer.INSTANCE.drawWithoutShadow(poses, label, this.panel.getX() + 4,
         this.getPickerY() + this.getTextYOffset(), this.getUiModule().textColorSetting.getValue());
      int previewSize = ColorPickerInput.PREVIEW_SIZE;
      int previewX = (int)this.getPickerX() + this.panel.getWidth() - previewSize - 3;
      int previewY = (int)this.getPickerY() + ColorPickerInput.previewOffset(this.getBaseHeight());
      if (!this.setting.opaqueColor) {
         this.renderPreviewCheckerboard(poses, previewX, previewY);
      }
      GuiDrawUtils.fillRect(poses, previewX, previewY, previewX + previewSize,
         previewY + previewSize, this.setting.getValue());
      if (!this.expanded) {
         return;
      }

      int size = this.pickerSize();
      int squareX = (int)this.getPickerX() + 5;
      int squareY = this.squareY();
      int alpha = this.storedColor().getAlpha();

      int hueColor = Color.HSBtoRGB(this.hsb[0], 1.0F, 1.0F);
      // Saturation and brightness are independent axes. A single four-corner
      // quad interpolates over two triangles and does not reproduce HSB values.
      // Compose white-to-hue with transparent-to-black to multiply by brightness.
      GuiDrawUtils.fillHorizontalGradient(poses, squareX, squareY, size, size, 0xFFFFFFFF, hueColor);
      GuiDrawUtils.fillVerticalGradient(poses, squareX, squareY, size, size, 0x00000000, 0xFF000000);
      Matrix4f matrix = poses.last().pose();
      int hueX = squareX;
      int hueY = this.hueY();
      GuiDrawUtils.fillHorizontalGradient(matrix, hueX, hueY, size, SLIDER_HEIGHT, HUE_COLORS);
      float hueMarker = hueX + this.markerOffset(this.hueMarkerX, this.hsb[0], size, this.draggingHue);
      Color hueOutline = this.draggingHue ? Color.WHITE : this.getAccentColor();
      GuiDrawUtils.fillRect(poses, hueMarker - 1.0F, hueY - 1.0F, hueMarker + 2.0F,
         hueY + SLIDER_HEIGHT + 1.0F, hueOutline);
      GuiDrawUtils.fillRect(poses, hueMarker, hueY, hueMarker + 1.0F, hueY + SLIDER_HEIGHT, Color.WHITE);

      Color selectedColor = Color.getHSBColor(this.hsb[0], this.hsb[1], this.hsb[2]);
      if (!this.setting.opaqueColor) {
         this.renderAlphaSlider(poses, hueX, this.alphaY(), size, selectedColor, alpha / 255.0F);
      }

      float markerX = squareX + this.markerOffset(this.saturationMarkerX, this.hsb[1], size, this.draggingSaturationBrightness);
      float markerY = squareY + this.markerOffset(this.brightnessMarkerY, 1.0F - this.hsb[2], size, this.draggingSaturationBrightness);
      if (!this.markersInitialized) this.markerExpansion.setValue(this.draggingSaturationBrightness);
      else this.markerExpansion.setTarget(this.draggingSaturationBrightness);
      this.markersInitialized = true;
      float markerSize = 3.0F + this.markerExpansion.updateAndGet();
      float luminance = (0.2126F * selectedColor.getRed() + 0.7152F * selectedColor.getGreen()
         + 0.0722F * selectedColor.getBlue()) / 255.0F;
      // Contrast is a discrete legibility choice, not a transition.
      int markerOutline = luminance > 0.5F ? Color.BLACK.getRGB() : Color.WHITE.getRGB();
      GuiDrawUtils.fillRect(poses, markerX - markerSize, markerY - markerSize,
         markerX + markerSize + 1.0F, markerY + markerSize + 1.0F, markerOutline);
      GuiDrawUtils.fillRect(poses, markerX - markerSize + 1.0F, markerY - markerSize + 1.0F,
         markerX + markerSize, markerY + markerSize, selectedColor.darker());

      int hexLeft = this.panel.getX() + 5;
      int hexWidth = Math.max(0, this.panel.getWidth() - 10);
      int hexY = this.hexY();
      StudioControlStyle.softRect(poses, hexLeft, hexY, hexWidth, this.getBaseHeight(),
         HEX_SURFACE);
      if (this.editing) GuiDrawUtils.drawRectOutline(poses, hexLeft, hexY,
         hexLeft + hexWidth - 1, hexY + this.getBaseHeight() - 1, this.hexError.isEmpty() ? this.getAccentColor() : Color.ORANGE);
      if (this.editing && this.hexDraft != null) {
         float textLeft = hexLeft + 3, available = Math.max(0, hexWidth - 6);
         String draftText = this.hexDraft.text();
         FontRenderer font = FontRenderer.INSTANCE;
         this.prepareHexWidths(font);
         float caret = this.hexWidths.width(this.hexDraft.caret(), font::getWidth);
         float total = this.hexWidths.width(draftText.length(), font::getWidth);
         this.hexScroll = TextEditorGeometry.scroll(this.hexScroll, caret, total, Math.max(0, available - 1));
         GuiDrawUtils.flush();
         ScissorStack.pushIntersection((int)textLeft, hexY, (int)available, this.getBaseHeight());
         try {
            float drawX = textLeft - this.hexScroll;
            if (this.hexDraft.hasSelection()) {
               float start = this.hexWidths.width(this.hexDraft.selectionStart(), font::getWidth);
               float end = this.hexWidths.width(this.hexDraft.selectionEnd(), font::getWidth);
               GuiDrawUtils.fillRect(poses, drawX + start, hexY + 2, drawX + end, hexY + this.getBaseHeight() - 2,
                  ColorUtils.withAlpha(this.getAccentColor(), 115));
               GuiDrawUtils.flush();
            }
            FontRenderer.INSTANCE.drawWithoutShadow(poses, draftText, drawX, hexY + this.getTextYOffset(), Color.WHITE);
            GuiDrawUtils.flush();
            GuiDrawUtils.fillRect(poses, drawX + caret, hexY + 2, drawX + caret + 1,
               hexY + this.getBaseHeight() - 2, Color.WHITE);
         } finally {
            try { GuiDrawUtils.flush(); }
            finally { ScissorStack.pop(); }
         }
      } else {
         FontRenderer.INSTANCE.drawWithoutShadow(poses, StudioControlStyle.fitText(this.storedHex, hexWidth - 6),
            hexLeft + 3, hexY + this.getTextYOffset(), Color.WHITE);
      }
      if (this.acceptsControlPointer(mouseX, mouseY)
         && inside(mouseX, mouseY, hexLeft, hexY, hexWidth, this.getBaseHeight())) {
         ClientScreen.cursor = CursorType.INPUT;
         this.getClickGui().setTooltipText(this.hexError.isEmpty()
            ? "Stored color\n#RRGGBB or #AARRGGBB. Enter applies, Escape cancels."
            : this.hexError);
      }
      this.updateControls(mouseX, mouseY);
      this.controls.forEach(control -> control.render(poses, mouseX, mouseY));
      if (this.dragConflict && this.acceptsControlPointer(mouseX, mouseY)) {
         this.getClickGui().setTooltipText("Color changed externally. Drag again to edit the current color.");
      }
   }

   private void applyPointer(double mouseX, double mouseY) {
      if (!this.hasDragCapture()) return;
      if (!this.dragColor.matches(this.storedColor())) {
         this.clearDragCapture();
         this.dragConflict = true;
         this.refreshStoredColor();
         return;
      }
      int size = this.pickerSize();
      float x = ColorPickerInput.fraction(mouseX, (int)this.getPickerX() + 5, size);
      float y = ColorPickerInput.fraction(mouseY, this.squareY(), size);
      if (!Float.isFinite(x) || !Float.isFinite(y) || !TextEditorGeometry.validPointer(mouseX, mouseY)) return;
      Color stored = this.storedColor();
      int alpha = stored.getAlpha();
      if (this.draggingSaturationBrightness) {
         if (!ColorPickerInput.updateSaturationBrightness(this.hsb, x, 1 - y)) return;
      } else if (this.draggingHue) {
         if (!ColorPickerInput.updateHue(this.hsb, x)) return;
      } else if (this.draggingAlpha && !this.setting.opaqueColor) {
         int requested = Math.round((1 - x) * 255);
         if (requested == alpha) return;
         this.commitDragColor(ColorUtils.withAlpha(stored, requested));
         return;
      } else return;
      Color rgb = Color.getHSBColor(this.hsb[0], this.hsb[1], this.hsb[2]);
      this.commitDragColor(ColorUtils.withAlpha(rgb, this.setting.opaqueColor ? 255 : alpha));
   }

   private boolean visiblePointer(double mouseX, double mouseY) {
      float top = this.panel.getY() + this.panel.getHeaderHeight();
      float bottom = this.panel.getY() + this.panel.getVisibleHeight();
      if (this.parentCloseState instanceof ModuleComponent module) {
         top = Math.max(top, this.panel.getY() + module.getYOffset() + module.getBaseHeight());
         bottom = Math.min(bottom, this.panel.getY() + module.getYOffset() + module.getHeight());
      }
      return EnumDropdownGeometry.hit(mouseX, mouseY, this.panel.getX(), this.panel.getWidth(),
         this.getPickerY(), this.getHeight(), top, bottom);
   }

   /** Child actions share the same clip and open-state checks as the editor's click routing. */
   boolean acceptsControlPointer(double mouseX, double mouseY) {
      return !this.isUnavailable() && this.expanded && this.parentCloseState.isOpen()
         && this.panel.isExpanded() && this.visiblePointer(mouseX, mouseY);
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return this.panel.isExpanded() && this.parentCloseState.isOpen() && this.setting.isVisible()
         && (this.visiblePointer(mouseX, mouseY)
            || this.expanded && this.hasDragCapture() && TextEditorGeometry.validPointer(mouseX, mouseY));
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         return;
      }
      if (!this.panel.isExpanded() || !this.visiblePointer(mouseX, mouseY) || !this.parentCloseState.isOpen()) return;
      // An active left-button gesture owns the picker until release or cancellation.
      if (button == 0 && this.hasDragCapture()) return;
      if (this.isHeaderHovered(mouseX, mouseY) && (button == 1 || button == 0)) {
         this.expanded = !this.expanded;
         if (!this.expanded) this.cancelInput();
         else this.refreshStoredColor();
         this.panel.updateLayout();
         return;
      }
      if (!this.expanded) {
         super.mouseClicked(mouseX, mouseY, button);
         return;
      }
      if (button == 0 && inside(mouseX, mouseY, this.panel.getX() + 5, this.hexY(), this.pickerSize(), this.getBaseHeight())) {
         if (!this.editing) this.beginHexEdit();
         else this.moveHexCaret(mouseX, modifier(GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT));
         return;
      }
      if (this.editing) this.cancelInput();
      this.updateControls(mouseX, mouseY);
      this.controls.forEach(control -> control.mouseClicked(mouseX, mouseY, button));
      if (button == 0) {
         // Input may arrive after an external color update but before the next render.
         this.refreshStoredColor();
         int left = (int)this.getPickerX() + 5;
         int top = this.squareY();
         int size = this.pickerSize();
         if (inside(mouseX, mouseY, left, top, size, size)) {
            this.draggingSaturationBrightness = true;
         } else if (inside(mouseX, mouseY, left, this.hueY(), size, SLIDER_HEIGHT)) {
            this.draggingHue = true;
         } else if (!this.setting.opaqueColor && inside(mouseX, mouseY, left, this.alphaY(), size, SLIDER_HEIGHT)) {
            this.draggingAlpha = true;
         }
         if (this.hasDragCapture()) {
            this.dragConflict = false;
            this.dragColor.begin(this.storedColor());
            this.applyPointer(mouseX, mouseY);
         }
      }
      super.mouseClicked(mouseX, mouseY, button);
   }

   private static boolean inside(double x, double y, int left, int top, int width, int height) {
      return x >= left && x < left + width && y >= top && y < top + height;
   }

   public boolean isHeaderHovered(double mouseX, double mouseY) {
      return mouseX > this.panel.getX() && mouseX < this.panel.getX() + this.panel.getWidth()
         && mouseY > this.panel.getY() + this.yOffset
         && mouseY < this.panel.getY() + this.yOffset + this.getBaseHeight();
   }

   @Override
   public void charTyped(char character) {
      if (this.isUnavailable()) {
         return;
      }
      if (this.editing) {
         this.insertHexText(String.valueOf(character));
         return;
      }
      this.controls.forEach(control -> control.charTyped(character));
      super.charTyped(character);
   }

   @Override
   public void textTyped(String text) {
      if (this.isUnavailable()) return;
      if (this.editing) this.insertHexText(text);
      else super.textTyped(text);
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      this.clearDragCapture();
      this.dragConflict = false;
      this.markersInitialized = false;
      this.hexOriginal = null;
      this.hexDraft = null;
      this.hexWidths = null;
      this.hexScroll = 0;
      this.hexError = "";
      this.controls.forEach(GuiElement::cancelInput);
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         this.cancelInput();
         return;
      }
      try {
         if (button == 0 && this.expanded && this.parentCloseState.isOpen()) this.applyPointer(mouseX, mouseY);
         this.controls.forEach(control -> control.mouseReleased(mouseX, mouseY, button));
         super.mouseReleased(mouseX, mouseY, button);
      } finally {
         if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) this.clearDragCapture();
      }
   }

   private void updateHsbFromColor(Color color) {
      Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), this.hsb);
      this.lastStoredColor = color;
      this.storedHex = ColorPickerInput.format(color, this.setting.opaqueColor);
   }

   private static class ModeControl extends BooleanSettingComponent {
      private final BooleanSupplier readMode;

      ModeControl(ColorSettingComponent editor, String label, BooleanSupplier readMode, Consumer<Boolean> writeMode) {
         super(editor.panel, editor, new BooleanSetting(label, readMode.getAsBoolean()));
         this.readMode = readMode;
         this.setting.setChangeCallback(() -> {
            boolean requested = this.setting.getValue();
            if (requested != this.readMode.getAsBoolean()) writeMode.accept(requested);
         });
         this.addFlags(ComponentFlag.PADDING_SHIFT);
      }

      @Override
      public boolean isMouseOver(double mouseX, double mouseY) {
         return ((ColorSettingComponent)this.parentCloseState).acceptsControlPointer(mouseX, mouseY)
            && super.isMouseOver(mouseX, mouseY);
      }

      void refreshMode() {
         boolean actual = this.readMode.getAsBoolean();
         if (this.setting.getValue() != actual) this.setting.setValue(actual);
      }

      @Override
      public void init() {
         this.refreshMode();
      }
   }

   private static class SyncControl extends ModeControl {
      SyncControl(ColorSettingComponent editor) {
         super(editor, "Sync", ((ColorSetting)editor.setting)::isSynced,
            ((ColorSetting)editor.setting)::setSynced);
      }
   }

   private static class PasteControl extends ColorActionButton {
      PasteControl(int yOffset, ColorSettingComponent editor) {
         super(yOffset, editor, "Paste", true, () -> {
            try {
               Color pasted = ColorPickerInput.parse(ClientAccess.schizoMinecraft.keyboardHandler.getClipboard(),
                  editor.storedColor().getAlpha(), editor.setting.opaqueColor);
               if (pasted == null) throw new IllegalArgumentException("Invalid hex color");
               editor.commitColor(pasted);
               editor.updateHsbFromColor(editor.storedColor());
               editor.pasteTimer.reset();
            } catch (RuntimeException failure) {
               editor.invalidPasteTimer.reset();
            }
         });
      }

      @Override
      public float getLabelOffsetX() {
         return this.panel.getWidth() * 0.75F - FontRenderer.INSTANCE.getWidth(this.getName()) / 2.0F;
      }

      @Override
      public String getName() {
         if (!this.editor.invalidPasteTimer.hasElapsed(1000L)) {
            return "Invalid";
         }
         return this.editor.pasteTimer.hasElapsed(1000L) ? super.getName() : "Pasted";
      }

      @Override
      public void render(PoseStack poses, double mouseX, double mouseY) {
         if (this.editor.isUnavailable()) {
            return;
         }
         GuiDrawUtils.fillRect(poses, this.panel.getX() + this.panel.getWidth() / 2.0F,
            this.panel.getY() + this.yOffset, this.panel.getX() + this.panel.getWidth(),
            this.panel.getY() + this.yOffset + this.getHeight(), this.getUiModule().colorSetting.getValue());
         super.render(poses, mouseX, mouseY);
      }
   }

   private static class CopyControl extends ColorActionButton {
      CopyControl(int yOffset, ColorSettingComponent editor) {
         super(yOffset, editor, "Copy", false, () -> {
            editor.copyFailed = !DraftClipboard.write(ColorPickerInput.format(editor.getSelectedColor(), editor.setting.opaqueColor),
               ClientAccess.schizoMinecraft.keyboardHandler::setClipboard);
            editor.copyTimer.reset();
         });
      }

      @Override
      public float getLabelOffsetX() {
         return this.panel.getWidth() * 0.25F - FontRenderer.INSTANCE.getWidth(this.getName()) / 2.0F;
      }

      @Override
      public String getName() {
         return this.editor.copyTimer.hasElapsed(1000L) ? super.getName() : this.editor.copyFailed ? "Failed" : "Copied";
      }

      @Override
      public void render(PoseStack poses, double mouseX, double mouseY) {
         if (this.editor.isUnavailable()) {
            return;
         }
         GuiDrawUtils.fillRect(poses, this.panel.getX(), this.panel.getY() + this.yOffset,
            this.panel.getX() + this.panel.getWidth() / 2.0F,
            this.panel.getY() + this.yOffset + this.getHeight(), this.getUiModule().colorSetting.getValue());
         super.render(poses, mouseX, mouseY);
      }
   }

   private static class RainbowControl extends ModeControl {
      RainbowControl(ColorSettingComponent editor) {
         super(editor, "Rainbow", ((ColorSetting)editor.setting)::isStoredRainbow,
            ((ColorSetting)editor.setting)::setRainbow);
      }
   }

   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (this.isUnavailable() || !this.parentCloseState.isOpen()) return false;
      if (action != KeyboardSettingControl.Action.ACTIVATE && action != KeyboardSettingControl.Action.SECONDARY) return false;
      this.expanded = !this.expanded;
      if (!this.expanded) this.cancelInput();
      else this.refreshStoredColor();
      this.panel.updateLayout();
      return true;
   }
}
