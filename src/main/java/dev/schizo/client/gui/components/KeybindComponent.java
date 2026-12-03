/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.gui.CursorType;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.gui.components.AbstractComponent;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.modules.Keybind;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.function.Function;

public class KeybindComponent extends AbstractComponent implements KeyboardSettingControl {
   private final ModuleComponent moduleRow;
   private final Setting<Keybind> bindingSetting;
   private boolean listening;
   private final CapturedSettingValue<Keybind> captureValue = new CapturedSettingValue<>();
   private boolean captureConflict;
   private final KeybindLabelCache keybindLabel = new KeybindLabelCache();
   private static final Color KEY_SURFACE = new Color(24, 24, 27, 245);
   private static final Color KEY_EDGE = new Color(66, 66, 70, 235);
   private Keybind conflictBinding;
   private long conflictCheckedAt;
   private String conflictText = "";

   @Override
   public void keyPressed(int keyCode) {
      if (!this.captureAvailable()) {
         this.cancelInput();
         return;
      }
      if (!this.listening) {
         return;
      }

      if (keyCode < 0) return;
      if (keyCode != KeybindCapturePolicy.CANCEL) {
         if (this.captureIsCurrent()) this.modifyKeybind(binding -> KeybindCapturePolicy.keyboard(binding, keyCode));
      }
      this.cancelInput();
      ClientContext.getClickGui().suppressEscapeClose();
   }

   /** The active screen routes mouse presses here before normal controls. */
   public void captureMouse(int button) {
      if (!this.captureAvailable() || !this.listening) {
         this.cancelInput();
         return;
      }
      if (button < 0 || button > 7) return;
      if (this.captureIsCurrent()) this.modifyKeybind(binding -> KeybindCapturePolicy.mouse(binding, button));
      this.cancelInput();
   }

   private boolean captureIsCurrent() {
      if (this.captureValue.matches(this.getKeybind())) return true;
      this.captureConflict = true;
      return false;
   }

   private void beginCapture() {
      if (this.listening) return;
      ClientContext.getClickGui().setKeybindCapture(this);
      this.captureValue.begin(this.getKeybind());
      this.captureConflict = false;
      this.listening = true;
   }

   public boolean captureAvailable() {
      return this.panel.acceptsModuleInput(moduleRow) && (bindingSetting==null || bindingSetting.isVisible());
   }

   @Override public void cancelInput() {
      this.listening=false;
      this.captureValue.clear();
      this.conflictBinding = null;
      var gui=ClientContext.getClickGui();
      if(gui!=null) gui.clearKeybindCapture(this);
   }

   public KeybindComponent(int index, ModuleComponent moduleRow) {
      super(moduleRow.getPanel(), index);
      this.moduleRow = moduleRow;
      this.bindingSetting = null;
   }

   public KeybindComponent(int index, ModuleComponent moduleRow, Setting<Keybind> bindingSetting) {
      super(moduleRow.getPanel(), index);
      this.moduleRow = moduleRow;
      this.bindingSetting = bindingSetting;
   }

   private Keybind getKeybind() {
      return this.bindingSetting == null
         ? this.moduleRow
            .module
            .getKeybind()
         : this.bindingSetting.getValue();
   }

   private void modifyKeybind(Function<Keybind, Keybind> modifier) {
      if (this.bindingSetting == null) {
         this.moduleRow
            .module
            .modifyKeybind(modifier);
      } else {
         this.bindingSetting
            .setValue(
               modifier.apply(
                  this.bindingSetting.getValue()
               )
            );
      }
   }

   @Override
   public boolean isMouseOver(double x, double y) {
      float top = this.panel.getY() + this.yOffset;
      float clipTop = Math.max(this.panel.getY() + this.panel.getHeaderHeight(),
         this.panel.getY() + this.moduleRow.getYOffset() + this.moduleRow.getBaseHeight());
      float clipBottom = Math.min(this.panel.getY() + this.panel.getVisibleHeight(),
         this.panel.getY() + this.moduleRow.getYOffset() + this.moduleRow.getHeight());
      return EnumDropdownGeometry.hit(x, y, this.panel.getX(), this.panel.getWidth(), top,
         this.getHeight(), clipTop, clipBottom);
   }

   private String conflicts(Keybind binding) {
      long now = System.nanoTime();
      if (binding.equals(this.conflictBinding) && now - this.conflictCheckedAt < 500_000_000L) return this.conflictText;
      this.conflictBinding = binding;
      this.conflictCheckedAt = now;
      this.conflictText = "";
      if (binding.isUnbound() || ClientContext.moduleRegistry == null) return "";
      int count = 0;
      StringBuilder names = new StringBuilder();
      for (Object entry : ClientContext.moduleRegistry.getRegistry()) {
         if (!(entry instanceof dev.schizo.client.modules.Module module)) continue;
         if (this.bindingSetting == null && module == this.moduleRow.module) continue;
         if (!KeybindCapturePolicy.conflicts(binding, module.getKeybind())) continue;
         if (count < 4) {
            if (count > 0) names.append(", ");
            names.append(module.getName());
         }
         count++;
      }
      if (count > 0) this.conflictText = "Shared module bind: " + names + (count > 4 ? " +" + (count - 4) : "");
      return this.conflictText;
   }

   boolean canSkipClippedRender() {
      return this.getClass() == KeybindComponent.class && !this.listening;
   }

   void resetClippedHover() {
      this.hovered = false;
      this.hoverAnimation.setValue(0F);
      if (!this.captureAvailable()) this.cancelInput();
   }

   @Override
   public void render(PoseStack stack, double mouseX, double mouseY) {
      if (!captureAvailable()) { cancelInput(); return; }
      super.render(stack, mouseX, mouseY);
      if (this.hovered || this.listening) ClientScreen.cursor = CursorType.INPUT;
      Keybind binding = this.getKeybind();
      float x = this.panel.getX(), y = this.panel.getY() + this.yOffset;
      float w = this.panel.getWidth(), h = this.getHeight();
      Color accent = this.getUiModule().colorSetting.getValue();
      StudioControlStyle.softRect(stack, x + 3, y + 1, w - 6, h - 2, KEY_SURFACE);
      GuiDrawUtils.drawRectOutline(stack, x + 3, y + 1, x + w - 4, y + h - 2,
         this.listening ? accent : KEY_EDGE);
      FontRenderer font = FontRenderer.INSTANCE;
      String label = this.listening ? "Press key / mouse" :
         this.keybindLabel.format(binding,
            this.bindingSetting == null ? binding.mode().getName() : this.bindingSetting.getName(), false);
      font.drawWithoutShadow(stack, StudioControlStyle.fitText(label, w - 12),
         x + 6, y + this.getTextYOffset(), this.getUiModule().textColorSetting.getValue());
      if (this.hovered || this.listening) {
         String conflict = this.conflicts(binding);
         ClientContext.getClickGui().setTooltipText(
            "Keybind: " + binding.getDisplayName() + "\nClick to capture; right-click cycles mode."
            + "\nEscape cancels; Delete clears."
            + (conflict.isEmpty() ? "" : "\n" + conflict)
            + (this.captureConflict ? "\nBinding changed externally. Capture again to edit the current binding." : ""));
      }
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (!this.captureAvailable()) { this.cancelInput(); return; }
      if (!this.isMouseOver(mouseX, mouseY) || !this.moduleRow.isOpen()) return;
      super.mouseClicked(mouseX, mouseY, button);
      if (this.listening) {
         this.captureMouse(button);
      } else if (button == 0) {
         this.beginCapture();
      } else if (button == 1) {
         this.captureConflict = false;
         this.modifyKeybind(KeybindCapturePolicy::nextMode);
      }
   }

   @Override
   public boolean keyboardAction(KeyboardSettingControl.Action action) {
      if (!this.captureAvailable()) return false;
      if (action == KeyboardSettingControl.Action.ACTIVATE) {
         this.beginCapture();
         return true;
      }
      if (action == KeyboardSettingControl.Action.SECONDARY && !this.listening) {
         this.captureConflict = false;
         this.modifyKeybind(KeybindCapturePolicy::nextMode);
         return true;
      }
      return false;
   }
}
