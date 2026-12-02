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
   private static final FloatAnimation.Curve FLOATING_SCROLL_CURVE = dev.schizo.client.gui.UiMotionPolicy::scrollProgress;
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
      this.updateLayout(this.sampleChildVisibility());
   }

   private void updateLayout(Predicate<GuiElement> visible) {
      int animatedScrollOffset = (int)this.displayedScrollOffset;
      int nextYOffset = this.getHeaderHeight()
         + 1
         + animatedScrollOffset;

      boolean category = this instanceof ModuleCategoryPanel;
      for (GuiElement child : this.children) {
         if (!visible.test(child)) {
            child.setYOffset(0);
         } else if (category && child.getClass() == ModuleComponent.class) {
            nextYOffset += ((ModuleComponent)child).layoutAt(nextYOffset);
         } else {
            child.setYOffset(nextYOffset);
            nextYOffset += child.getHeight();
         }
      }

      this.contentHeight = nextYOffset - animatedScrollOffset;
      this.updateViewportBounds(visible);
   }

   /** Content geometry is already measured; a vertical move changes only the viewport. */
   private void updateViewportBounds(Predicate<GuiElement> visible) {
      this.height = PanelBounds.viewportHeight(this.contentHeight, this.getHeightLimit(),
         this.heightLimitDisabled && !this.isDocked());
      this.recoverScrollOffset();
      float bounded = (float)PanelBounds.clampScroll(this.displayedScrollOffset, this.contentHeight, this.height);
      if (bounded != this.displayedScrollOffset) {
         int shift = PanelBounds.scrollPixelDelta(this.displayedScrollOffset, bounded);
         this.displayedScrollOffset = bounded;
         this.scrollAnimation.setValue(bounded);
         this.shiftVisibleRows(shift, visible);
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
            if (!(this instanceof ModuleCategoryPanel)) this.updateLayout();
            else if (this.y != previousY) this.updateViewportBounds(this.sampleChildVisibility());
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

   private void renderScrollFade(PoseStack poseStack, int alpha, boolean top,
                                 int headerHeight, int visibleContent, int panelWidth, Color uiColor) {
      if (alpha == 0) return;
      int transparent = ColorUtils.toArgb(uiColor, 0);
      int opaque = ColorUtils.toArgb(uiColor, alpha);
      float fadeHeight = Math.min(10F, visibleContent);
      GuiDrawUtils.fillVerticalGradient(poseStack, this.x,
         top ? this.y + headerHeight : this.y + headerHeight + visibleContent - fadeHeight,
         panelWidth, fadeHeight, top ? opaque : transparent, top ? transparent : opaque);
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
      Predicate<GuiElement> visible = coherentCategory ? this.sampleChildVisibility() : null;
      if (coherentCategory) {
         if (this.expanded || expansionValue > 0) {
            for (GuiElement child : this.children) {
               if (child instanceof ModuleComponent module && visible.test(child)) {
                  module.prepareFrameHeight();
               }
            }
         }
         this.updateLayout(visible);
      }
      this.recoverScrollOffset();
      float scrollTarget = (float)this.scrollOffset;
      if (this.scrollAnimation.needsTimedTarget(scrollTarget)) {
         this.scrollAnimation.setTarget(scrollTarget,
            dev.schizo.client.gui.UiMotionPolicy.durationMillis(140L, this.getUiModule().getAnimationSpeed()));
      }
      float sampled = coherentCategory && !this.isDocked()
         ? this.scrollAnimation.getValue(FLOATING_SCROLL_CURVE) : this.scrollAnimation.getValue();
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
            if (coherentCategory) this.shiftVisibleRows(shift, visible);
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
      boolean headerActive = expansionValue > 0.25F || headerHovered;
      if (this.headerAlphaAnimation.needsTimedTarget(headerActive)) {
         this.headerAlphaAnimation.setTarget(headerActive,
            dev.schizo.client.gui.UiMotionPolicy.durationMillis(200L, ui.getAnimationSpeed()));
      }
      float headerAlpha = PanelBounds.headerAlphaFactor(this.headerAlphaAnimation.getValue());
      UIModule.StyleChoice style = ui.styleSetting.getValue();
      boolean schizoStyle = docked || style == UIModule.StyleChoice.SCHIZO;
      boolean refined = !docked && this instanceof ModuleCategoryPanel;
      float foregroundAlpha = refined ? PanelBounds.floatingHeaderForeground(headerAlpha) : headerAlpha;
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
         applyHeaderAlpha(headerSurface, headerAlpha)
      );
      if (refined) {
         boolean hoverActive = headerHovered || this.dragging;
         if (this.headerHoverAnimation.needsTimedTarget(hoverActive)) {
            this.headerHoverAnimation.setTarget(hoverActive,
               dev.schizo.client.gui.UiMotionPolicy.durationMillis(120L, ui.getAnimationSpeed()));
         }
         int hoverAlpha = Math.round(24 * this.headerHoverAnimation.getValue());
         if (hoverAlpha > 0) GuiDrawUtils.fillRect(poseStack, this.x, this.y, this.x + panelWidth,
            this.y + headerHeight, ColorUtils.withAlpha(uiColor, hoverAlpha));
         if (!outline) {
            GuiDrawUtils.fillRect(poseStack, this.x, this.y, this.x + panelWidth, this.y + 1,
               applyHeaderAlpha(uiColor, headerAlpha));
         }
         float cx = this.x + panelWidth - 9, cy = this.y + headerHeight / 2.0F;
         Color indicatorColor = applyHeaderAlpha(Color.WHITE, foregroundAlpha);
         GuiDrawUtils.fillRect(poseStack, cx - 3, cy - 0.5F, cx + 3, cy + 0.5F, indicatorColor);
         float vertical = 3.0F * (1.0F - expansionValue);
         if (vertical > 0.01F) GuiDrawUtils.fillRect(poseStack, cx - 0.5F, cy - vertical,
            cx + 0.5F, cy + vertical, indicatorColor);
      } else if (schizoStyle) {
         Color railColor = applyHeaderAlpha(uiColor, headerAlpha);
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
         applyHeaderAlpha(docked || refined ? Color.WHITE : schizoStyle ? uiColor : Color.white, foregroundAlpha)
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

      boolean bottomFade = this.displayedScrollOffset > Math.min(-this.contentHeight + this.height, 0);
      boolean topFade = this.displayedScrollOffset < 0;
      boolean updateBottomFade = this.bottomScrollFadeAnimation.needsTimedTarget(bottomFade);
      boolean updateTopFade = this.topScrollFadeAnimation.needsTimedTarget(topFade);
      if (updateBottomFade || updateTopFade) {
         long fadeDuration = dev.schizo.client.gui.UiMotionPolicy.durationMillis(200L, ui.getAnimationSpeed());
         if (updateBottomFade) this.bottomScrollFadeAnimation.setTarget(bottomFade, fadeDuration);
         if (updateTopFade) this.topScrollFadeAnimation.setTarget(topFade, fadeDuration);
      }
      int bottomAlpha = PanelBounds.scrollFadeAlpha(this.bottomScrollFadeAnimation.getValue(), expansionValue, visibleContent);
      int topAlpha = PanelBounds.scrollFadeAlpha(this.topScrollFadeAnimation.getValue(), expansionValue, visibleContent);
      boolean drawOutline = !docked && outline;
      boolean overlayDrawn = PanelBounds.hasOverlay(bottomAlpha, topAlpha, drawOutline);
      // Advance the animations even when no geometry is visible. The idle
      // overlay does not need a matrix copy, depth translation or buffer work.
      if (overlayDrawn) {
         poseStack.pushPose();
         try {
            poseStack.translate(0.0F, 0.0F, 500.0F);
            this.renderScrollFade(poseStack, bottomAlpha, false, headerHeight, visibleContent, panelWidth, uiColor);
            this.renderScrollFade(poseStack, topAlpha, true, headerHeight, visibleContent, panelWidth, uiColor);
            if (drawOutline) {
               float outlineHeight = headerHeight + visibleContent + 0.5F;
               if (outlineHeight <= headerHeight + 2) outlineHeight = headerHeight;
               GuiDrawUtils.drawRectOutline(poseStack, this.x - 1, this.y - 1,
                  this.x + panelWidth, this.y + outlineHeight, this.applyHeaderAlpha(uiColor));
            }
         } finally {
            poseStack.popPose();
         }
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
      return applyHeaderAlpha(color, PanelBounds.headerAlphaFactor(this.headerAlphaAnimation.getValue()));
   }

   private static Color applyHeaderAlpha(Color color, float alphaFactor) {
      int alpha = PanelBounds.headerAlpha(color.getAlpha(), alphaFactor);
      return alpha == color.getAlpha() ? color : ColorUtils.withAlpha(color, alpha);
   }

   public boolean isMouseOverHeader(double mouseX, double mouseY) {
      return PanelBounds.containsHeader(this.x, this.y, this.getWidth(), this.getHeaderHeight(), mouseX, mouseY);
   }

}
