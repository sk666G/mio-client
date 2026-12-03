/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.screens;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.modules.client.HUDModule;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;

public final class HudMarginController implements ClientAccess {
   private final HudMarginDrag drag = new HudMarginDrag();
   private HudMarginDrag.Gesture gesture;
   private int initialWidth, initialHeight, lastApplied;
   private final FloatAnimation horizontalOverlayOpacity = new FloatAnimation();
   private final FloatAnimation verticalOverlayOpacity = new FloatAnimation();

   private boolean isOverHorizontalMargin(double mouseX) {
      HUDModule hud = MixinModuleRegistry.gameHud;
      return mouseX
            < hud.getSafeX()
               + 1
         || mouseX
            > ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth()
               - hud.getSafeX()
               - 1;
   }

   public void render(
      PoseStack poseStack, int mouseX, int mouseY
   ) {
      HUDModule hud = MixinModuleRegistry.gameHud;
      int screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
      int screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
      // Render is read-only. Only the owning drag/release event can edit margins.
      boolean showHorizontalMargin = this.drag.horizontal()
         || !this.drag.active() && this.isOverHorizontalMargin(mouseX);
      boolean showVerticalMargin = this.drag.vertical()
         || !this.drag.active() && this.isOverVerticalMargin(mouseY);
      this.horizontalOverlayOpacity
         .setTarget(
            showHorizontalMargin
               ? 1.4e+02F
               : 0.0F,
            250L
         );
      this.verticalOverlayOpacity
         .setTarget(
            showVerticalMargin
                  && this.horizontalOverlayOpacity
                        .getValue()
                     == 0.0F
               ? 1.4e+02F
               : 0.0F,
            250L
         );
      if (this.horizontalOverlayOpacity
            .getValue()
         > 0.0F) {
         int horizontalOverlayColor = ColorUtils.toArgb(
            Color.black,
            (int)this.horizontalOverlayOpacity
               .getValue()
         );
         GuiDrawUtils.fillRect(
            poseStack,
            0.0F,
            0.0F,
            hud.getSafeX(),
            screenHeight,
            horizontalOverlayColor
         );
         GuiDrawUtils.fillRect(
            poseStack,
            screenWidth
               - hud.getSafeX(),
            0.0F,
            screenWidth,
            screenHeight,
            horizontalOverlayColor
         );
      } else if (this.verticalOverlayOpacity
            .getValue()
         > 0.0F) {
         int verticalOverlayColor = ColorUtils.toArgb(
            Color.black,
            (int)this.verticalOverlayOpacity
               .getValue()
         );
         GuiDrawUtils.fillRect(
            poseStack,
            0.0F,
            0.0F,
            screenWidth,
            hud.getSafeY(),
            verticalOverlayColor
         );
         GuiDrawUtils.fillRect(
            poseStack,
            0.0F,
            screenHeight
               - hud.getSafeY(),
            screenWidth,
            screenHeight,
            verticalOverlayColor
         );
      }
   }

   public boolean active() { return this.drag.active(); }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button != 0 || !Double.isFinite(mouseX) || !Double.isFinite(mouseY)) return false;
      if (this.active()) return true;
      var window = ClientAccess.schizoMinecraft.getWindow();
      this.initialWidth = window.getGuiScaledWidth();
      this.initialHeight = window.getGuiScaledHeight();
      if (initialWidth <= 0 || initialHeight <= 0 || mouseX < 0 || mouseY < 0
         || mouseX > initialWidth || mouseY > initialHeight) return false;
      this.drag.press(this.isOverHorizontalMargin(mouseX), this.isOverVerticalMargin(mouseY),
         mouseX > initialWidth / 2.0, mouseY > initialHeight / 2.0);
      if (!this.active()) return false;
      HUDModule hud = MixinModuleRegistry.gameHud;
      boolean horizontal = this.drag.horizontal();
      this.lastApplied = horizontal ? hud.getSafeX() : hud.getSafeY();
      this.gesture = this.drag.grab(horizontal ? mouseX : mouseY,
         horizontal ? initialWidth : initialHeight, lastApplied);
      return true;
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button) {
      if (!this.active() || button != 0) return false;
      var window = ClientAccess.schizoMinecraft.getWindow();
      HUDModule hud = MixinModuleRegistry.gameHud;
      boolean horizontal = this.drag.horizontal();
      int current = horizontal ? hud.getSafeX() : hud.getSafeY();
      if (window.getGuiScaledWidth() != initialWidth || window.getGuiScaledHeight() != initialHeight
         || current != lastApplied || !Double.isFinite(mouseX) || !Double.isFinite(mouseY)) {
         this.cancel();
         return true;
      }
      int maximum = Math.min(horizontal ? 20 : 10, gesture.extent() / 2);
      int next = gesture.valueAt(horizontal ? mouseX : mouseY, maximum);
      if (next != current) {
         if (horizontal) hud.setSafeX(next);
         else hud.setSafeY(next);
         this.lastApplied = horizontal ? hud.getSafeX() : hud.getSafeY();
      }
      return true;
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (!this.active() || button != 0) return false;
      try {
         this.mouseDragged(mouseX, mouseY, button);
      } finally {
         this.clear();
      }
      return true;
   }

   public void cancel() {
      if (!this.active()) return;
      HUDModule hud = MixinModuleRegistry.gameHud;
      boolean horizontal = this.drag.horizontal();
      int current = horizontal ? hud.getSafeX() : hud.getSafeY();
      int original = gesture.initial();
      this.clear();
      // A newer external edit has priority over the abandoned gesture.
      if (current == lastApplied && current != original) {
         if (horizontal) hud.setSafeX(original);
         else hud.setSafeY(original);
      }
   }

   private void clear() {
      this.drag.release();
      this.gesture = null;
   }

   private boolean isOverVerticalMargin(double mouseY) {
      HUDModule hud = MixinModuleRegistry.gameHud;
      return mouseY
            < hud.getSafeY()
               + 1
         || mouseY
            > ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight()
               - hud.getSafeY()
               - 1;
   }

}
