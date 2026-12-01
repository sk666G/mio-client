/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.panels;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.utils.ClampedInterpolatedFloat;
import dev.schizo.client.utils.inventory.RegistryContainer;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.render.GuiScaleUtils;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.settings.NamedEntry;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class Panel implements RegistryContainer, GuiElement, NamedEntry {
   public final ArrayList<GuiElement> children = new ArrayList<>();
   protected final ClampedInterpolatedFloat expansionAnimation = new ClampedInterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(),
      true,
      180L
   );
   private final FloatAnimation scrollAnimation = new FloatAnimation();
   private float displayedScrollOffset;
   private final FloatAnimation topScrollFadeAnimation = new FloatAnimation();
   private final FloatAnimation bottomScrollFadeAnimation = new FloatAnimation();
   private final FloatAnimation headerAlphaAnimation = new FloatAnimation();
   private final FloatAnimation headerHoverAnimation = new FloatAnimation();
   private static final dev.schizo.client.gui.components.FittedLabelCache HEADER_LABELS = new dev.schizo.client.gui.components.FittedLabelCache(64);
   private final String name;
   protected final int baseWidth;
   public int dragOffsetX;
   public int dragOffsetY;
   protected boolean expanded;
   protected int y;
   protected int x;
   protected boolean dragging;
   private int height;
   private int contentHeight;
   private boolean heightLimitDisabled;
   private double scrollOffset;
   private int dockWidth;
   private int dockHeight;

   public void setDockedGeometry(int x, int y, int width, int height) {
      if (this.x == x && this.y == y && this.dockWidth == width && this.dockHeight == height) return;
      this.x = x;
      this.y = y;
      this.dockWidth = Math.max(1, width);
      this.dockHeight = Math.max(this.getHeaderHeight() + 1, height);
      this.updateLayout();
   }

   public boolean canFocusModule(ModuleComponent module) {
      return this.expanded && this.children.contains(module) && this.isChildVisible(module);
   }

   /** Reveal the header immediately, using the current layout rather than a synthetic mouse wheel event. */
   public void revealModuleHeader(ModuleComponent module) {
      this.revealModuleRow(module, module);
   }

   public void revealModuleRow(ModuleComponent module, dev.schizo.client.gui.GuiElement row) {
      if (!this.canFocusModule(module)) return;
      if (row != module) {
         if (!module.canFocusSetting(row)) return;
         module.synchronizeLayoutHeight();
      }
      this.updateLayout();
      if (!(row instanceof dev.schizo.client.gui.components.AbstractComponent component)) return;
      int rowTop = row.getYOffset() - (int)this.displayedScrollOffset;
      double target = PanelBounds.revealRow(this.displayedScrollOffset, rowTop, component.getBaseHeight(),
         this.getHeaderHeight(), this.contentHeight, this.height);
      this.setScrollImmediately(target);
      this.updateLayout();
   }

   private void setScrollImmediately(double offset) {
      this.scrollOffset = offset;
      this.displayedScrollOffset = (float)offset;
      this.scrollAnimation.setValue(this.displayedScrollOffset);
   }

   public void resetScroll() {
      this.setScrollImmediately(0);
      this.updateLayout();
   }

   public boolean isDocked() {
      return this.dockWidth > 0;
   }

   public void updateLayout() {
      int animatedScrollOffset = (int)this.displayedScrollOffset;
      int nextYOffset = this.getHeaderHeight()
         + 1
         + animatedScrollOffset;

      Predicate<GuiElement> visible = this.sampleChildVisibility();
      for (GuiElement child : this.children) {
         if (!visible.test(child)) {
            child.setYOffset(0);
         } else {
            child.setYOffset(nextYOffset);
            nextYOffset += child.getHeight();
         }
      }

      int heightLimit = this.getHeightLimit();
      this.contentHeight = nextYOffset - animatedScrollOffset;
      if (this.heightLimitDisabled && !this.isDocked()) {
         this.height = this.contentHeight;
      } else {
         this.height = Math.min(
            this.contentHeight, heightLimit
         );
      }
      this.recoverScrollOffset();
      float bounded = (float)PanelBounds.clampScroll(this.displayedScrollOffset, this.contentHeight, this.height);
      if (bounded != this.displayedScrollOffset) {
         this.displayedScrollOffset = bounded;
         this.scrollAnimation.setValue(bounded);
         this.shiftVisibleRows((int)bounded - animatedScrollOffset, visible);
      }
   }

   /** Translate the freshly laid-out rows without measuring panel content a second time. */
   private void shiftVisibleRows(int shift, Predicate<GuiElement> visible) {
      if (shift == 0) return;
      for (GuiElement child : this.children) {
         if (visible.test(child)) child.setYOffset(child.getYOffset() + shift);
      }
   }

   private void recoverScrollOffset() {
      this.scrollOffset = PanelBounds.clampScroll(this.scrollOffset, this.contentHeight, this.height);
   }

   public int getVisibleHeight() {
      return PanelBounds.visibleHeight(this.getHeaderHeight(), this.height, this.getExpansionValue());
   }

   public void disableHeightLimit() {
      this.heightLimitDisabled = true;
   }

   protected int getHeightLimit() {
      if (this.isDocked()) return this.dockHeight;
      float guiScale = 1.0F;
      if (ClientAccess.schizoMinecraft.screen instanceof ClientScreen clientScreen
         )
       {
         guiScale = clientScreen.getGuiScale();
      }

      if (ClientAccess.schizoMinecraft.screen instanceof dev.schizo.client.gui.screens.ClickGuiScreen clickGui) {
         return PanelBounds.ensureHeaderVisible((int)clickGui.panelBottom() - this.y, this.getHeaderHeight());
      }
      int computedLimit = (int)((GuiScaleUtils.getBaseScaledHeight() - 50) / guiScale);
      return PanelBounds.ensureHeaderVisible(computedLimit, this.getHeaderHeight());
   }

   @Override
   public int getHeight() {
      return this.height;
   }

   public ArrayList getChildren() {
      return this.children;
   }

   public boolean isExpanded() { return this.expanded; }

   /** Restore committed category state without replaying an animation on screen entry. */
   public void restoreExpanded(boolean expanded) {
      this.setExpanded(expanded);
      this.expansionAnimation.setValue(expanded ? 1.0F : 0.0F);
   }

   public void setExpanded(boolean expanded) {
      boolean wasExpanded=this.expanded;
      this.expanded = expanded;
      if(wasExpanded&&!expanded) this.cancelInput();
   }

   @Override public void cancelInput() {
      this.setDragging(false);
      this.children.forEach(child->child.cancelInput());
   }

   public void setX(int x) {
      this.x = x;
   }

   public int getWidth() {
      if (this.isDocked()) return this.dockWidth;
      return this.baseWidth
         + (UIModule.INSTANCE
               .styleSetting
               .getValue())
            .getWidthPadding();
   }

   public void setDragging(boolean requestedDragging) {
      if (this.dragging == requestedDragging) {
         return;
      }
      if (!requestedDragging || !ClientContext.getClickGui().isPanelDragging()) {
         this.dragging = requestedDragging;
         ClientContext.getClickGui().setPanelDragging(requestedDragging);
      }
   }

   public boolean isDragging() {
      return this.dragging;
   }

   private static double getDragScale() {
      return GuiScaleUtils.getScaleMultiplier();
   }

   public void updateDragPosition(int mouseX, int mouseY) {
      if (this.dragging) {
         double guiScale = getDragScale();
         double width = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth() / guiScale;
         double height = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight() / guiScale;
         if (ClientAccess.schizoMinecraft.screen instanceof dev.schizo.client.gui.screens.ClickGuiScreen clickGui) {
            int previousY = this.y;
            this.setX(PanelBounds.clampPosition(mouseX - this.dragOffsetX, width, this.getWidth()));
            this.setY(PanelBounds.clampPosition(mouseY - this.dragOffsetY, clickGui.panelPositionBottom(this), this.getHeaderHeight()));
            // The category prepass already laid out rows at the old Y. Only a
            // vertical move can change its available viewport height.
            if (!(this instanceof ModuleCategoryPanel) || this.y != previousY) this.updateLayout();
         } else {
            this.placeWithinViewport(mouseX - this.dragOffsetX, mouseY - this.dragOffsetY, width, height);
         }
      }
   }

   public void placeWithinViewport(int x, int y, double width, double height) {
      this.setX(PanelBounds.clampPosition(x, width, this.getWidth()));
      this.setY(PanelBounds.clampPosition(y, height, this.getVisibleHeight()));
   }

   public float getExpansionValue() {
      return this.expansionAnimation
         .getValue();
   }

   @Override
   public void keyPressed(int keyCode) {
      if (this.expanded) {
         for (GuiElement child : this.children) {
            if (this.isChildVisible(child)) {
               child.keyPressed(keyCode);
            }
         }
      }
   }

   public void setY(int y) {
      this.y = y;
   }

   public int getHeaderHeight() {
      UIModule ui = this.getUiModule();
      int standard = ui.styleSetting.getValue().getHeaderHeight();
      boolean compact = this instanceof ModuleCategoryPanel && !this.isDocked() && ui.compactSetting.getValue();
      return dev.schizo.client.gui.FloatingPanelDensity.headerHeight(standard, FontRenderer.INSTANCE.getHeight(), compact);
   }

   @Override
   public String getName() {
      return this.name;
   }

   public Panel(String name) {
      this.name = name;
      this.baseWidth = 92;
      this.dragOffsetX = 0;
      this.expanded = true;
      this.y = 5;
      this.x = 5;
      this.dragging = false;
      this.expansionAnimation.setValue(1.0F);
      this.headerAlphaAnimation
         .setValue(
            1.0F
         );
   }

   @Override
   public boolean register(Object child) {
      return this.registerChild(
         (GuiElement)child
      );
   }

   @Override
   public void init() {
      if (this.expanded) {
         for (GuiElement child : this.children) {
            child.init();
         }
      }
   }

   @Override
   public boolean unregister(Object child) {
      GuiElement element = (GuiElement)child;

      return this.getRegistry().remove(element);
   }

   public int getY() {
      return this.y;
   }

   @Override
   public List<GuiElement> getRegistry() {
      return this.children;
   }

   public int getX() {
      return this.x;
   }

   private boolean renderScrollFade(PoseStack poseStack, float fadeAmount, boolean top,
                                    int headerHeight, int visibleContent, float expansionValue, Color uiColor) {
      int alpha = PanelBounds.scrollFadeAlpha(fadeAmount, expansionValue, visibleContent);
      if (alpha == 0) return false;
      int transparent = ColorUtils.toArgb(uiColor, 0);
      int opaque = ColorUtils.toArgb(uiColor, alpha);
      float fadeHeight = Math.min(10F, visibleContent);
      GuiDrawUtils.fillVerticalGradient(poseStack, this.x,
         top ? this.y + headerHeight : this.y + headerHeight + visibleContent - fadeHeight,
         this.getWidth(), fadeHeight, top ? opaque : transparent, top ? transparent : opaque);
      return true;
   }

   public void addChildren(GuiElement... children) {
      for (GuiElement child : children) {
         this.addChild(child);
      }
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      this.prepareFrameGeometry();
      this.renderPreparedFrame(poseStack, mouseX, mouseY);
   }

   /** Advance geometry only; pointer-dependent controls remain in the drawing pass. */
   protected final void prepareFrameGeometry() {
      this.expansionAnimation.setTarget(this.expanded ? 1.0F : 0.0F);
      float expansionValue = this.expansionAnimation
         .updateAndGet();
      // Category heights are sampled before assigning any row positions.
      // Other panel types retain their existing update/draw contract.
      boolean coherentCategory = this instanceof ModuleCategoryPanel;
      if (coherentCategory) {
         if (this.expanded || expansionValue > 0) {
            Predicate<GuiElement> visible = this.sampleChildVisibility();
            for (GuiElement child : this.children) {
               if (child instanceof ModuleComponent module && visible.test(child)) {
                  module.prepareFrameHeight();
               }
            }
         }
         this.updateLayout();
      }
      this.recoverScrollOffset();
      this.scrollAnimation.setTarget((float)this.scrollOffset,
         dev.schizo.client.gui.UiMotionPolicy.durationMillis(140L, this.getUiModule().getAnimationSpeed()));
      float sampled = this.scrollAnimation.getValue();
      if (sampled != this.displayedScrollOffset) {
         float previous = this.displayedScrollOffset;
         // Category geometry is current because updateLayout ran above.
         // Keep the new sample within the measured viewport and reuse that layout.
         float bounded = coherentCategory
            ? (float)PanelBounds.clampScroll(sampled, this.contentHeight, this.height) : sampled;
         this.displayedScrollOffset = bounded;
         if (bounded != sampled) this.scrollAnimation.setValue(bounded);
         int shift = PanelBounds.scrollPixelDelta(previous, bounded);
         if (shift != 0) {
            if (coherentCategory) this.shiftVisibleRows(shift, this.sampleChildVisibility());
            else this.updateLayout();
         }
      }
   }

   /** Draw the already-sampled frame without advancing expansion or scrolling again. */
   protected final void renderPreparedFrame(PoseStack poseStack, double mouseX, double mouseY) {
      UIModule ui = this.getUiModule();
      int panelWidth = this.getWidth();
      int headerHeight = this.getHeaderHeight();
      boolean docked = this.isDocked();
      boolean outline = ui.lineSetting.getValue();
      boolean headerHovered = PanelBounds.containsHeader(this.x, this.y, panelWidth, headerHeight, mouseX, mouseY);
      Color uiColor = ui.colorSetting.getValue();
      float expansionValue = this.getExpansionValue();
      boolean coherentCategory = this instanceof ModuleCategoryPanel;
      this.headerAlphaAnimation
         .setTarget(
            expansionValue
                  > 0.25F
               || headerHovered,
            dev.schizo.client.gui.UiMotionPolicy.durationMillis(200L, ui.getAnimationSpeed())
         );
      UIModule.StyleChoice style = ui.styleSetting.getValue();
      boolean schizoStyle = docked || style == UIModule.StyleChoice.SCHIZO;
      boolean refined = !docked && this instanceof ModuleCategoryPanel;
      Color headerSurface = refined ? ui.backgroundSetting.getValue()
         : schizoStyle ? ui.buttonSetting.getValue() : uiColor;
      float headerVerticalOffset = outline
         ? 0.0F
         : 0.5F;
      GuiDrawUtils.fillRect(
         poseStack,
         this.x,
         this.y,
         this.x + panelWidth,
         this.y + headerHeight + headerVerticalOffset,
         this.applyHeaderAlpha(headerSurface)
      );
      if (refined) {
         this.headerHoverAnimation.setTarget(headerHovered || this.dragging,
            dev.schizo.client.gui.UiMotionPolicy.durationMillis(120L, ui.getAnimationSpeed()));
         float hover = this.headerHoverAnimation.getValue();
         if (hover > 0) GuiDrawUtils.fillRect(poseStack, this.x, this.y, this.x + panelWidth,
            this.y + headerHeight, ColorUtils.withAlpha(uiColor, Math.round(24 * hover)));
         if (!outline) {
            GuiDrawUtils.fillRect(poseStack, this.x, this.y, this.x + panelWidth, this.y + 1,
               this.applyHeaderAlpha(uiColor));
         }
         float cx = this.x + panelWidth - 9, cy = this.y + headerHeight / 2.0F;
         GuiDrawUtils.fillRect(poseStack, cx - 3, cy - 0.5F, cx + 3, cy + 0.5F, this.applyHeaderAlpha(Color.WHITE));
         float vertical = 3.0F * (1.0F - expansionValue);
         if (vertical > 0.01F) GuiDrawUtils.fillRect(poseStack, cx - 0.5F, cy - vertical,
            cx + 0.5F, cy + vertical, this.applyHeaderAlpha(Color.WHITE));
      } else if (schizoStyle) {
         Color railColor = this.applyHeaderAlpha(uiColor);
         GuiDrawUtils.fillRect(
            poseStack,
            this.x,
            this.y,
            this.x + 2.0F,
            this.y + headerHeight,
            railColor
         );
         GuiDrawUtils.fillRect(
            poseStack,
            this.x + 2.0F,
            this.y + headerHeight - 1.0F,
            this.x + panelWidth,
            this.y + headerHeight,
            ColorUtils.withAlpha(railColor, docked ? 35 : 90)
         );
      }

      FontRenderer headerFont = FontRenderer.INSTANCE;
      float titleInset = schizoStyle || refined ? 7.0F : 2.0F;
      String title = HEADER_LABELS.fit(this.name, panelWidth - titleInset - (refined ? 16 : 3),
         headerFont.isCustomRendererAvailable() ? headerFont.measurementIdentity() : null, headerFont::getWidth);
      headerFont.drawWithShadow(
         poseStack,
         title,
         this.x + titleInset,
         this.y
            + headerHeight / 2.0F
            - FontRenderer.INSTANCE.getHeight() / 2.0F
            + headerVerticalOffset,
         this.applyHeaderAlpha(docked || refined ? Color.WHITE : schizoStyle ? uiColor : Color.white)
      );
      int visibleContent = Math.max(0, PanelBounds.visibleHeight(headerHeight, this.height, expansionValue) - headerHeight);
      int clipBottom = headerHeight + visibleContent;
      if (visibleContent > 0) {
         GuiDrawUtils.flush();
         ScissorStack.push(
            this.x - 1,
            this.y
               + headerHeight,
            panelWidth + 1,
            visibleContent
         );
      }

      try {
         Color backgroundColor = UIModule.INSTANCE
            .backgroundSetting
            .getValue();
         if (visibleContent > 0 && !this.children.isEmpty()) {
            GuiDrawUtils.fillRect(
               poseStack,
               this.x,
               this.y
                  + headerHeight,
               this.x
                  + panelWidth,
               this.y
                     + this.height
                  + 0.5F,
               backgroundColor
            );
            Predicate<GuiElement> childVisible = this.sampleChildVisibility();
            for (GuiElement child : this.children) {
               if (!childVisible.test(child)) {
                  if (coherentCategory && child instanceof ModuleComponent module) module.clearFramePointer();
                  continue;
               }
               if (coherentCategory && child instanceof ModuleComponent module) {
                  boolean visible = dev.schizo.client.gui.AnimatedRowClip.intersects(
                     child.getYOffset(), child.getHeight(), headerHeight, clipBottom);
                  // The geometry prepass is authoritative. Open modules still
                  // update captured controls when scrolled outside the viewport.
                  module.updateFramePointer(mouseX, mouseY, visible);
                  if (visible) child.render(poseStack, mouseX, mouseY);
               } else {
                  // Non-category children may establish geometry in update().
                  child.update(mouseX, mouseY);
                  if (dev.schizo.client.gui.AnimatedRowClip.intersects(
                     child.getYOffset(), child.getHeight(), headerHeight, clipBottom)) {
                     child.render(poseStack, mouseX, mouseY);
                  }
               }
            }
         }
      } finally {
         if (visibleContent > 0) {
            try {
               GuiDrawUtils.flush();
            } finally {
               ScissorStack.pop();
            }
         }
      }

      boolean overlayDrawn = false;
      poseStack.pushPose();
      try {
         poseStack.translate(
            0.0F,
            0.0F,
            500.0F
         );
         this.bottomScrollFadeAnimation
            .setTarget(
               this.displayedScrollOffset
                  > Math.min(
                     -this.contentHeight
                        + this.height,
                     0
                  ),
               dev.schizo.client.gui.UiMotionPolicy.durationMillis(200L, this.getUiModule().getAnimationSpeed())
            );
         this.topScrollFadeAnimation
            .setTarget(
               this.displayedScrollOffset < 0,
               dev.schizo.client.gui.UiMotionPolicy.durationMillis(200L, this.getUiModule().getAnimationSpeed())
            );
         overlayDrawn = this.renderScrollFade(poseStack, this.bottomScrollFadeAnimation.getValue(),
            false, headerHeight, visibleContent, expansionValue, uiColor);
         overlayDrawn |= this.renderScrollFade(poseStack, this.topScrollFadeAnimation.getValue(),
            true, headerHeight, visibleContent, expansionValue, uiColor);
         if (!this.isDocked() && UIModule.INSTANCE.lineSetting.getValue()) {
            overlayDrawn = true;
            float outlineHeight = this.getVisibleHeight()
               + 0.5F;
            if (outlineHeight
               <= this.getHeaderHeight()
                  + (2)) {
               outlineHeight = this.getHeaderHeight();
            }

            GuiDrawUtils.drawRectOutline(
               poseStack,
               this.x - 1,
               this.y - 1,
               this.x
                  + this.getWidth(),
               this.y + outlineHeight,
               this.applyHeaderAlpha(uiColor)
            );
         }
      } finally {
         poseStack.popPose();
      }
      // Keep the category's displayed row positions until the next layout pass.
      if (!coherentCategory) this.updateLayout();
      // The body flush already submitted the header and all clipped geometry.
      // Keep the final flush for collapsed panels and any newly drawn overlay.
      if (!coherentCategory || visibleContent <= 0 || overlayDrawn) GuiDrawUtils.flush();
   }

   public boolean acceptsModuleInput(ModuleComponent module) {
      return this.expanded && module.isOpen() && this.children.contains(module) && this.isChildVisible(module);
   }

   public boolean acceptsSettingInput(SettingComponent<?> setting) {
      if (!this.expanded || !setting.getParentCloseState().isOpen()) {
         return false;
      }
      GuiElement owner = setting.getParentCloseState() instanceof ModuleComponent module ? module : setting;
      return this.children.contains(owner) && this.isChildVisible(owner);
   }

   /** Sample per traversal, never retain a filter across input events or frames. */
   protected Predicate<GuiElement> sampleChildVisibility() {
      return this::isChildVisible;
   }

   protected boolean isChildVisible(GuiElement child) {
      return true;
   }

   public void addChild(GuiElement child) {
      this.children.add(child);
   }

   public boolean isFullyExpanded() {
      return this.expanded && this.expansionAnimation.currentValue >= 1.0F;
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return mouseX >= this.x
         && mouseX
            <= this.x
               + this.getWidth()
         && mouseY >= this.y
         && mouseY
            <= this.y
               + this.getVisibleHeight();
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (this.isMouseOverHeader(mouseX, mouseY)) {
         if (!this.isDocked() && button == 1) this.setExpanded(!this.expanded);
         return;
      }

      if (this.expanded && this.isMouseOver(mouseX, mouseY)) {
         for (GuiElement child : this.children) {
            if (this.isChildVisible(child)) {
               child.mouseClicked(mouseX, mouseY, button);
            }
         }
      }
   }

   /** Hit-test only visible module headers in the clipped content area. */
   public ModuleComponent findVisibleModuleAt(double mouseX, double mouseY) {
      if (!this.expanded || !this.isMouseOver(mouseX, mouseY) || this.isMouseOverHeader(mouseX, mouseY)) return null;
      for (GuiElement child : this.children) {
         if (child instanceof ModuleComponent module && this.isChildVisible(child)
            && module.isMouseOver(mouseX, mouseY)) return module;
      }
      return null;
   }

   public boolean registerChild(GuiElement child) {
      return this.getRegistry()
         .add(child);
   }

   @Override
   public void mouseReleased(double mouseX, double mouseY, int button) {
      if (this.expanded) {
         for (GuiElement child : this.children) {
            child.mouseReleased(mouseX, mouseY, button);
         }
      }
   }

   @Override
   public void mouseScrolled(double mouseX, double mouseY, double scrollAmount) {
      if (this.expanded) {
         if (this.isMouseOver(mouseX, mouseY)
            && (!this.heightLimitDisabled || this.isDocked())) {
            this.scrollOffset = PanelBounds.scrollBy(this.scrollOffset, scrollAmount, this.contentHeight, this.height);
         }

         for (GuiElement child : this.children) {
            if (this.isChildVisible(child)) {
               child.mouseScrolled(mouseX, mouseY, scrollAmount);
            }
         }
      }
   }

   @Override
   public void charTyped(char character) {
      if (this.expanded) {
         for (GuiElement child : this.children) {
            if (this.isChildVisible(child)) {
               child.charTyped(character);
            }
         }
      }
   }

   protected Color applyHeaderAlpha(Color color) {
      float alphaFactor = this.headerAlphaAnimation
               .getValue()
            * 0.5F
         + 0.5F;
      return ColorUtils.withAlpha(
         color,
         color.getAlpha()
            / 255.0F
            * alphaFactor
      );
   }

   public boolean isMouseOverHeader(double mouseX, double mouseY) {
      return PanelBounds.containsHeader(this.x, this.y, this.getWidth(), this.getHeaderHeight(), mouseX, mouseY);
   }

}
