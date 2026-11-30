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
import dev.schizo.client.gui.CloseState;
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
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class ColorSettingComponent extends SettingComponent<Color> implements CloseState {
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
   private final float[] hsb = new float[3];
   private Color lastStoredColor;
   private Color hexOriginal;
   private String hexDraft = "";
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
      this.lastStoredColor = this.storedColor();
   }

   private void beginHexEdit() {
      this.getClickGui().setEditingSetting(this);
      this.hexOriginal = this.storedColor();
      this.hexDraft = ColorPickerInput.format(this.hexOriginal, this.setting.opaqueColor);
      this.hexError = "";
      this.editing = true;
   }

   private void commitHexEdit() {
      if (!this.storedColor().equals(this.hexOriginal)) {
         this.hexError = "Color changed externally. Escape and reopen.";
         return;
      }
      Color color = ColorPickerInput.parse(this.hexDraft, this.hexOriginal.getAlpha(), this.setting.opaqueColor);
      if (color == null) {
         this.hexError = "Use #RGB, #RRGGBB or #AARRGGBB.";
         return;
      }
      this.commitColor(color);
      this.updateHsbFromColor(this.storedColor());
      this.cancelInput();
   }
   protected final InterpolatedFloat saturationMarkerX = new InterpolatedFloat(0.35F, true);
   protected final InterpolatedFloat brightnessMarkerY = new InterpolatedFloat(0.35F, true);
   protected final InterpolatedFloat hueMarkerX = new InterpolatedFloat(0.35F, true);
   protected final InterpolatedFloat alphaMarkerX = new InterpolatedFloat(0.35F, true);
   private final ClampedInterpolatedFloat markerContrast = new ClampedInterpolatedFloat(0.35F, false);
   private final ClampedInterpolatedFloat markerExpansion = new ClampedInterpolatedFloat(0.35F, true);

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
         switch (keyCode) {
            case 256 -> this.cancelInput();
            case 257, 335 -> this.commitHexEdit();
            case 259 -> {
               if (!this.hexDraft.isEmpty()) this.hexDraft = this.hexDraft.substring(0, this.hexDraft.length() - 1);
               this.hexError = "";
            }
            case 65, 86 -> {
               long window = ClientAccess.schizoMinecraft.getWindow().handle();
               boolean control = org.lwjgl.glfw.GLFW.glfwGetKey(window, 341) == 1
                  || org.lwjgl.glfw.GLFW.glfwGetKey(window, 345) == 1;
               if (control && keyCode == 65) this.hexDraft = "";
               if (control && keyCode == 86) {
                  String pasted = ClientAccess.schizoMinecraft.keyboardHandler.getClipboard().strip();
                  if (ColorPickerInput.parse(pasted, this.hexOriginal.getAlpha(), this.setting.opaqueColor) != null) {
                     this.hexDraft = pasted;
                     this.hexError = "";
                  } else this.hexError = "Invalid hexadecimal color.";
               }
            }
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

   private void renderPreviewCheckerboard(PoseStack poses) {
      int x = (int)this.getPickerX() + this.panel.getWidth() - 11;
      int y = (int)this.getPickerY() + 2;
      int light = 0xFFFFFFFF;
      int dark = 0xFFAAAAAA;
      for (int row = 0; row < 2; row++) {
         for (int column = 0; column < 2; column++) {
            int color = (row + column) % 2 == 0 ? light : dark;
            GuiDrawUtils.fillRect(poses, x + column * 4, y + row * 4, x + column * 4 + 4, y + row * 4 + 4, color);
         }
      }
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
      int cell = 4;
      for (int left = 0; left < width; left += cell) {
         for (int top = 0; top < SLIDER_HEIGHT; top += cell) {
            int checker = ((left / cell + top / cell) & 1) == 0 ? 0xFFFFFFFF : 0xFF999999;
            GuiDrawUtils.fillRect(poses, x + left, y + top, Math.min(x + width, x + left + cell),
               Math.min(y + SLIDER_HEIGHT, y + top + cell), checker);
         }
      }
      int rgb = color.getRGB() & 0x00FFFFFF;
      GuiDrawUtils.fillHorizontalGradient(poses, x, y, width, SLIDER_HEIGHT, rgb | 0xFF000000, rgb);
      this.alphaMarkerX.setTarget((width - 1) * (1.0F - alpha));
      float markerX = x + this.alphaMarkerX.updateAndGet();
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
         control.setYOffset(controlY - this.panel.getY());
         control.update(mouseX, mouseY);
      }
   }

   @Override
   public void render(PoseStack poses, double mouseX, double mouseY) {
      super.render(poses, mouseX, mouseY);
      if (this.isUnavailable() || !this.expanded) {
         this.saturationMarkerX.setValue(0.0F);
         this.brightnessMarkerY.setValue(0.0F);
         this.hueMarkerX.setValue(0.0F);
         this.alphaMarkerX.setValue(0.0F);
      }
      if (this.isUnavailable()) {
         return;
      }

      this.refreshStoredColor();
      String label = StudioControlStyle.fitText(this.setting.getName(), this.panel.getWidth() - 22);
      FontRenderer.INSTANCE.drawWithoutShadow(poses, label, this.panel.getX() + 4,
         this.getPickerY() + this.getTextYOffset(), this.getUiModule().textColorSetting.getValue());
      float previewX = this.getPickerX() + this.panel.getWidth() - 11;
      float previewY = this.getPickerY() + 2;
      if (!this.setting.opaqueColor) {
         this.renderPreviewCheckerboard(poses);
      }
      GuiDrawUtils.fillRect(poses, previewX, previewY, previewX + 8, previewY + 8, this.setting.getValue());
      if (!this.expanded) {
         return;
      }

      int size = this.pickerSize();
      int squareX = (int)this.getPickerX() + 5;
      int squareY = this.squareY();
      if (this.draggingSaturationBrightness || this.draggingHue || this.draggingAlpha) {
         ClientScreen.cursor = CursorType.POINTER;
         this.applyPointer(mouseX, mouseY);
      }
      int alpha = this.storedColor().getAlpha();

      int hueColor = Color.HSBtoRGB(this.hsb[0], 1.0F, 1.0F);
      GuiDrawUtils.fillRect(poses, squareX, squareY, squareX + size, squareY + size, hueColor);
      GuiDrawUtils.fillGradientRect(poses.last().pose(), squareX, squareY, size, size,
         0xFFFFFFFF, hueColor, 0xFF000000, 0xFF000000);
      Matrix4f matrix = poses.last().pose();
      int hueX = squareX;
      int hueY = this.hueY();
      GuiDrawUtils.fillHorizontalGradient(matrix, hueX, hueY, size, SLIDER_HEIGHT, HUE_COLORS);
      this.hueMarkerX.setTarget(this.hsb[0] * Math.max(size - 1, 0));
      float hueMarker = hueX + this.hueMarkerX.updateAndGet();
      Color hueOutline = this.draggingHue ? Color.WHITE : this.getAccentColor();
      GuiDrawUtils.fillRect(poses, hueMarker - 1.0F, hueY - 1.0F, hueMarker + 2.0F,
         hueY + SLIDER_HEIGHT + 1.0F, hueOutline);
      GuiDrawUtils.fillRect(poses, hueMarker, hueY, hueMarker + 1.0F, hueY + SLIDER_HEIGHT, Color.WHITE);

      Color selectedColor = Color.getHSBColor(this.hsb[0], this.hsb[1], this.hsb[2]);
      if (!this.setting.opaqueColor) {
         this.renderAlphaSlider(poses, hueX, this.alphaY(), size, selectedColor, alpha / 255.0F);
      }

      this.saturationMarkerX.setTarget(this.hsb[1] * Math.max(size - 1, 0));
      this.brightnessMarkerY.setTarget((1.0F - this.hsb[2]) * Math.max(size - 1, 0));
      float markerX = squareX + this.saturationMarkerX.updateAndGet();
      float markerY = squareY + this.brightnessMarkerY.updateAndGet();
      this.markerExpansion.setTarget(this.draggingSaturationBrightness ? 1.0F : 0.0F);
      float markerSize = 3.0F + this.markerExpansion.updateAndGet();
      float luminance = (0.2126F * selectedColor.getRed() + 0.7152F * selectedColor.getGreen()
         + 0.0722F * selectedColor.getBlue()) / 255.0F;
      this.markerContrast.setTarget(luminance > 0.5F ? 1.0F : 0.0F);
      int markerOutline = this.markerContrast.updateAndGet() > 0.5F ? Color.BLACK.getRGB() : Color.WHITE.getRGB();
      GuiDrawUtils.fillRect(poses, markerX - markerSize, markerY - markerSize,
         markerX + markerSize + 1.0F, markerY + markerSize + 1.0F, markerOutline);
      GuiDrawUtils.fillRect(poses, markerX - markerSize + 1.0F, markerY - markerSize + 1.0F,
         markerX + markerSize, markerY + markerSize, selectedColor.darker());

      int hexLeft = this.panel.getX() + 5;
      int hexWidth = Math.max(0, this.panel.getWidth() - 10);
      int hexY = this.hexY();
      StudioControlStyle.softRect(poses, hexLeft, hexY, hexWidth, this.getBaseHeight(),
         new Color(32, 32, 35, 245));
      if (this.editing) GuiDrawUtils.drawRectOutline(poses, hexLeft, hexY,
         hexLeft + hexWidth - 1, hexY + this.getBaseHeight() - 1, this.hexError.isEmpty() ? this.getAccentColor() : Color.ORANGE);
      String hex = this.editing ? this.hexDraft + "_" : ColorPickerInput.format(this.storedColor(), this.setting.opaqueColor);
      FontRenderer.INSTANCE.drawWithoutShadow(poses, StudioControlStyle.fitText(hex, hexWidth - 6),
         hexLeft + 3, hexY + this.getTextYOffset(), Color.WHITE);
      if (inside(mouseX, mouseY, hexLeft, hexY, hexWidth, this.getBaseHeight())) {
         ClientScreen.cursor = CursorType.INPUT;
         this.getClickGui().setTooltipText(this.hexError.isEmpty()
            ? "Stored color\n#RRGGBB or #AARRGGBB. Enter applies, Escape cancels."
            : this.hexError);
      }
      this.updateControls(mouseX, mouseY);
      this.controls.forEach(control -> control.render(poses, mouseX, mouseY));
   }

   private void applyPointer(double mouseX, double mouseY) {
      int size = this.pickerSize();
      float x = ColorPickerInput.fraction(mouseX, (int)this.getPickerX() + 5, size);
      float y = ColorPickerInput.fraction(mouseY, this.squareY(), size);
      if (!Float.isFinite(x) || !Float.isFinite(y)) return;
      int alpha = this.storedColor().getAlpha();
      if (this.draggingSaturationBrightness) {
         this.hsb[1] = x;
         this.hsb[2] = 1 - y;
      } else if (this.draggingHue) this.hsb[0] = x;
      else if (this.draggingAlpha && !this.setting.opaqueColor) alpha = Math.round((1 - x) * 255);
      else return;
      Color rgb = Color.getHSBColor(this.hsb[0], this.hsb[1], this.hsb[2]);
      this.commitColor(ColorUtils.withAlpha(rgb, this.setting.opaqueColor ? 255 : alpha));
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

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return super.isMouseOver(mouseX, mouseY) || this.draggingHue || this.draggingSaturationBrightness || this.draggingAlpha;
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         return;
      }
      if (!this.visiblePointer(mouseX, mouseY) || !this.parentCloseState.isOpen()) return;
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
         return;
      }
      if (this.editing) this.cancelInput();
      this.updateControls(mouseX, mouseY);
      this.controls.forEach(control -> control.mouseClicked(mouseX, mouseY, button));
      if (button == 0) {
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
         this.applyPointer(mouseX, mouseY);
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
         if (this.hexDraft.length() < 9 && ("0123456789abcdefABCDEF".indexOf(character) >= 0
            || character == '#' && this.hexDraft.isEmpty())) {
            this.hexDraft += character;
            this.hexError = "";
         }
         return;
      }
      this.controls.forEach(control -> control.charTyped(character));
      super.charTyped(character);
   }

   @Override
   public void cancelInput() {
      super.cancelInput();
      this.draggingSaturationBrightness=false;
      this.draggingHue=false;
      this.draggingAlpha=false;
      this.hexOriginal = null;
      this.hexDraft = "";
      this.hexError = "";
      this.controls.forEach(GuiElement::cancelInput);
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      if (this.isUnavailable()) {
         this.cancelInput();
         return;
      }
      if (button == 0 && this.expanded && this.parentCloseState.isOpen()) this.applyPointer(mouseX, mouseY);
      this.controls.forEach(control -> control.mouseReleased(mouseX, mouseY, button));
      super.mouseReleased(mouseX, mouseY, button);
      this.draggingSaturationBrightness = false;
      this.draggingHue = false;
      this.draggingAlpha = false;
   }

   private void updateHsbFromColor(Color color) {
      Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), this.hsb);
      this.lastStoredColor = color;
   }

   private static class SyncControl extends BooleanSettingComponent {
      SyncControl(ColorSettingComponent editor) {
         super(editor.panel, editor, new BooleanSetting("", ((ColorSetting)editor.setting).isSynced()));
         this.setting.setChangeCallback(() -> ((ColorSetting)editor.setting).setSynced(this.setting.getValue()));
         this.addFlags(ComponentFlag.PADDING_SHIFT);
      }

      @Override
      public void init() {
         ColorSettingComponent editor = (ColorSettingComponent)this.parentCloseState;
         this.setting.setValue(((ColorSetting)editor.getSetting()).isSynced());
      }

      @Override
      public void render(PoseStack poses, double mouseX, double mouseY) {
         super.render(poses, mouseX, mouseY);
         drawCenteredLabel(poses, "Sync", this.panel, this.yOffset, this.getTextYOffset(), this.getHoverAnimationValue(),
            this.getUiModule().textColorSetting.getValue());
      }
   }

   private static class PasteControl extends ColorActionButton {
      PasteControl(int yOffset, ColorSettingComponent editor) {
         super(yOffset, editor, "Paste", () -> {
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
         super(yOffset, editor, "Copy", () -> {
            ClientAccess.schizoMinecraft.keyboardHandler.setClipboard(ColorUtils.toHex(editor.getSelectedColor(), true));
            editor.copyTimer.reset();
         });
      }

      @Override
      public float getLabelOffsetX() {
         return this.panel.getWidth() * 0.25F - FontRenderer.INSTANCE.getWidth(this.getName()) / 2.0F;
      }

      @Override
      public String getName() {
         return this.editor.copyTimer.hasElapsed(1000L) ? super.getName() : "Copied";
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

   private static class RainbowControl extends BooleanSettingComponent {
      RainbowControl(ColorSettingComponent editor) {
         super(editor.panel, editor, new BooleanSetting("", ((ColorSetting)editor.setting).isRainbow()));
         this.setting.setChangeCallback(() -> ((ColorSetting)editor.setting).setRainbow(this.setting.getValue()));
         this.addFlags(ComponentFlag.PADDING_SHIFT);
      }

      @Override
      public void render(PoseStack poses, double mouseX, double mouseY) {
         super.render(poses, mouseX, mouseY);
         drawCenteredLabel(poses, "Rainbow", this.panel, this.yOffset, this.getTextYOffset(), this.getHoverAnimationValue(),
            this.getUiModule().textColorSetting.getValue());
      }
   }

   private static void drawCenteredLabel(PoseStack poses, String text, Panel panel, int yOffset,
      float textYOffset, float hoverOffset, Color color) {
      FontRenderer.INSTANCE.drawWithShadow(poses, text,
         panel.getX() + panel.getWidth() / 2.0F - FontRenderer.INSTANCE.getWidth(text) / 2.0F,
         panel.getY() + textYOffset - hoverOffset + yOffset, color);
   }
}
