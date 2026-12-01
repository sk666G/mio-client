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
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.gui.panels.ModuleCategoryPanel;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.utils.InterpolatedFloat;
import dev.schizo.client.render.MaskShaderRenderer;
import dev.schizo.client.gui.CursorType;
import dev.schizo.client.gui.UiMotionPolicy;
import dev.schizo.client.utils.world.Season;
import dev.schizo.client.render.RenderUtils;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiProjectionUtils;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.render.GuiScaleUtils;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.modules.render.BlurModule;
import dev.schizo.client.SchizoClient;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public class ClientScreen extends Screen implements ClientAccess {

   private static final Identifier AERO_TEXTURE = Identifier.fromNamespaceAndPath(
      "schizo", "textures/aero.png"
   );
   private static UIModule getUiModule() {
      return ClientContext.getModule(UIModule.class);
   }

   private static BlurModule getBlurModule() {
      return ClientContext.getModule(BlurModule.class);
   }
   private static final long TRANSITION_DURATION_NANOS = 180_000_000L;
   private static final int MAX_SEASONAL_PARTICLES = 12;
   protected static final int PANEL_START_X = 10;
   protected static final int PANEL_START_Y = 5;
   protected static final int PANEL_GAP = 3;
   private static final float TOOLTIP_BACKGROUND_DEPTH = 500.0F;
   private static final float TOOLTIP_PAD = 5.0F;
   private static final Color TOOLTIP_SURFACE = new Color(18, 18, 21, 248);
   private static final Color TOOLTIP_EDGE = new Color(66, 66, 70, 235);
   private static final Color TOOLTIP_DETAIL = new Color(214, 214, 220);
   private final TooltipPresentation tooltipPresentation = new TooltipPresentation();
   private static final float SCREEN_CONTENT_DEPTH = 1000.0F;

   public static CursorType cursor = CursorType.STANDARD;
   protected final ArrayList<Panel> panels = new ArrayList<>();
   protected final List<SnowflakeParticle> seasonalParticles = new ArrayList<>();
   private final boolean winterSeason;
   protected final InterpolatedFloat hoverMouseX = new InterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(), true, 80L
   );
   protected final InterpolatedFloat hoverMouseY = new InterpolatedFloat(
      () -> this.getUiModule().getAnimationSpeed(), true, 80L
   );
   protected boolean panelDragging = false;
   private Panel pointerOwner;
   private boolean windowWasFocused = true;
   protected float guiScale;
   protected boolean closing;
   protected String tooltipText = "";
   private ScreenTooltipLayout.Wrapped cachedTooltip;
   private String cachedTooltipText;
   private Object cachedTooltipFont;
   private float cachedTooltipMaxWidth;
   private int cachedTooltipMaxLines;
   private long cachedTooltipNanos;
   protected long lastHoverNanos = 0L;
   protected long transitionStartedNanos;
   private Screen parentScreen;
   protected boolean escapeCloseAllowed;
   private boolean skipOpeningTransition;

   public Screen getParentScreen() {
      return this.parentScreen;
   }

   public boolean isClosing() {
      return this.closing;
   }

   public void suppressEscapeClose() {
      this.escapeCloseAllowed = false;
   }

   public void markHovered() {
      this.lastHoverNanos = System.nanoTime();
   }

   public void resetSeasonalParticles() {
      this.seasonalParticles.clear();
      if (!this.winterSeason) {
         return;
      }

      for (int particleIndex = 0;
         particleIndex
            < MAX_SEASONAL_PARTICLES;
         particleIndex++
      ) {
         this.seasonalParticles.add(new SnowflakeParticle());
      }
   }

   public float getTransitionOpacity() {
      if (UiMotionPolicy.isReducedMotion()) {
         return this.closing ? 0.0F : 1.0F;
      }
      return ScreenTransitionTiming.opacity(System.nanoTime(), this.transitionStartedNanos,
         TRANSITION_DURATION_NANOS, this.closing);
   }

   public void setPanelDragging(boolean dragging) {
      this.panelDragging = dragging;
   }

   public boolean hasMenuParent() {
      return this.getParentScreen() instanceof TitleScreen
         || this.getParentScreen() instanceof DisconnectedScreen
         || this.getParentScreen() instanceof JoinMultiplayerScreen;
   }

   public boolean isPanelDragging() {
      return this.panelDragging;
   }

   public float getGuiScale() {
      return this.guiScale;
   }

   protected boolean isPanelVisible(Panel panel) {
      return true;
   }

   protected boolean usesExclusivePanelPointer() { return false; }

   protected boolean isPanelPointerObscured(double x, double y) { return false; }

   protected boolean hasPanelPointerCapture() { return this.pointerOwner != null; }

   private Panel resolvePanelPointer(double x, double y) {
      if (this.pointerOwner != null && this.panels.contains(this.pointerOwner) && this.isPanelVisible(this.pointerOwner)) return this.pointerOwner;
      if (this.isPanelPointerObscured(x, y)) return null;
      for (int i = this.panels.size() - 1; i >= 0; i--) {
         Panel panel = this.panels.get(i);
         if (this.isPanelVisible(panel) && panel.isMouseOver(x, y)) return panel;
      }
      return null;
   }

   protected boolean canDragPanel(Panel panel) {
      return true;
   }

   protected float resolveGuiScale(float preferredScale) {
      return preferredScale;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   protected ClientScreen() {
      super(Component.literal(SchizoClient.NAME));
      this.winterSeason = Season.WINTER.containsMonth(LocalDate.now().getMonthValue());
      this.resetSeasonalParticles();
   }

   protected void reset() {
      this.tooltipPresentation.reset();
      this.lastHoverNanos = 0L;
   }

   public void onMouseClick(double mouseX, double mouseY, int button) {
   }

   private void clearTooltipCache() {
      this.tooltipPresentation.reset();
      this.cachedTooltip=null;
      this.cachedTooltipText=null;
      this.cachedTooltipFont=null;
   }

   private ScreenTooltipLayout.Wrapped resolveTooltip(float lineHeight) {
      if(this.tooltipText.isBlank()) return null;
      float maxWidth=Math.min(300F,GuiScaleUtils.getScaledWidth()-2*TOOLTIP_PAD);
      int maxLines=(int)((GuiScaleUtils.getScaledHeight()-2*TOOLTIP_PAD)/lineHeight);
      Object fontToken=FontRenderer.INSTANCE.measurementIdentity();
      long now=System.nanoTime();
      if(fontToken==null || this.cachedTooltip==null || this.cachedTooltipFont!=fontToken
         || !this.tooltipText.equals(this.cachedTooltipText) || maxWidth!=this.cachedTooltipMaxWidth
         || maxLines!=this.cachedTooltipMaxLines || now-this.cachedTooltipNanos>=500_000_000L) {
         this.cachedTooltip=ScreenTooltipLayout.wrap(this.tooltipText,maxWidth,maxLines,FontRenderer.INSTANCE::getWidth);
         this.cachedTooltipText=this.tooltipText;
         this.cachedTooltipFont=fontToken;
         this.cachedTooltipMaxWidth=maxWidth;
         this.cachedTooltipMaxLines=maxLines;
         this.cachedTooltipNanos=now;
      }
      return this.cachedTooltip;
   }

   /** Custom dashboard content can contribute help before the shared tooltip pass. */
   protected void prepareTooltip(int mouseX,int mouseY) {}

   public void setTooltipText(String text) {
      this.tooltipText = text == null ? "" : text;
   }

   @Override
   public void tick() {
      if (!this.closing && ClientAccess.schizoMinecraft.screen == this) {
         boolean focused = GLFW.glfwGetWindowAttrib(ClientAccess.schizoMinecraft.getWindow().handle(),
            GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
         if (this.windowWasFocused && !focused) this.cancelTransientInput();
         this.windowWasFocused = focused;
      }
      if (this.closing && ClientAccess.schizoMinecraft.screen == this
         && ScreenTransitionTiming.complete(System.nanoTime(), this.transitionStartedNanos,
            TRANSITION_DURATION_NANOS, UiMotionPolicy.isReducedMotion())) {
         for (Panel panel : this.panels) {
            panel.setDragging(false);
         }

         Screen destination = this.parentScreen;
         this.setParentScreen(null);
         if (destination != null && destination != this) {
            ClientAccess.schizoMinecraft.setScreen(destination);
         } else {
            this.onClose();
         }
      }
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.closing) return true;
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) this.pointerOwner = null;
      event = new MouseButtonEvent(
         event.x()
            / GuiScaleUtils.calculateScaleMultiplier(this.guiScale),
         event.y()
            / GuiScaleUtils.calculateScaleMultiplier(this.guiScale),
         event.buttonInfo()
      );

      for (int panelIndex = this.panels.size() - 1; panelIndex >= 0; panelIndex--) {
         Panel panel = this.panels
            .get(panelIndex);
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            panel.setDragging(false);
         }
         panel.mouseReleased(
            event.x(), event.y(), event.button()
         );
      }

      this.onMouseRelease(
         event.x(), event.y(), event.button()
      );
      return super.mouseReleased(event);
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      if (this.closing) return true;
      if (this.activeKeybindCapture() != null) return true;
      SettingComponent<?> owner = this.ownedSetting();
      if (owner != null) {
         SettingComponent<?> editor = this.validateFocusedSetting(owner);
         if (editor != null) editor.textTyped(event.codepointAsString());
         return true; // An invalidated draft still owns this input event.
      }
      String characters = event.codepointAsString();
      for (int panelIndex = this.panels.size() - 1; panelIndex >= 0; panelIndex--) {
         Panel panel = this.panels.get(panelIndex);
         if (!this.isPanelVisible(panel)) continue;
         for (int index = 0; index < characters.length(); index++) {
            panel.charTyped(characters.charAt(index));
         }
      }

      return super.charTyped(event);
   }

   private dev.schizo.client.gui.components.KeybindComponent activeKeybindCapture() {
      var gui = ClientContext.getClickGui();
      if (gui == null) return null;
      var capture = gui.getKeybindCapture();
      return capture != null && this.panels.contains(capture.getPanel()) ? capture : null;
   }

   protected boolean routeKeybindMouseCapture(int button) {
      var capture = this.activeKeybindCapture();
      if (capture == null) return false;
      if (!this.isPanelVisible(capture.getPanel()) || !capture.captureAvailable()) {
         capture.cancelInput();
         return true; // An invalidated capture must not reinterpret this press.
      }
      capture.captureMouse(button);
      return true;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.closing) {
         return false;
      }
      if (this.routeKeybindMouseCapture(event.button())) return true;

      event = new MouseButtonEvent(
         event.x()
            / GuiScaleUtils.calculateScaleMultiplier(this.guiScale),
         event.y()
            / GuiScaleUtils.calculateScaleMultiplier(this.guiScale),
         event.buttonInfo()
      );
      boolean handledByScreen = super.mouseClicked(event, doubleClick);
      Panel draggedPanel = null;
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) this.pointerOwner = null;

      for (int panelIndex = this.panels.size() - 1; panelIndex >= 0; panelIndex--) {
         Panel panel = this.panels
            .get(panelIndex);
         if (!this.isPanelVisible(panel)
            || (!panel.isMouseOverHeader(event.x(), event.y()) && !panel.isMouseOver(event.x(), event.y()))) {
            continue;
         }
         if (this.usesExclusivePanelPointer() && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) this.pointerOwner = panel;
         if (this.canDragPanel(panel) && panel.isMouseOverHeader(event.x(), event.y())
            && event.button() == 0
            && !panel.isDragging()) {
            draggedPanel = panel;
            panel.setDragging(true);
            panel.dragOffsetX = (int)(
               event.x()
                  - panel.getX()
            );
            panel.dragOffsetY = (int)(
               event.y()
                  - panel.getY()
            );
         }

         panel.mouseClicked(
            event.x(), event.y(), event.button()
         );
         break;
      }

      if (draggedPanel != null) {
         this.panels.remove(draggedPanel);
         this.panels.add(draggedPanel);
      }

      this.reset();
      this.onMouseClick(
         event.x(), event.y(), event.button()
      );
      return handledByScreen;
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (this.closing) return true;
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      mouseX /= scale;
      mouseY /= scale;
      if (verticalAmount != 0.0) {
         for (int index = this.panels.size() - 1; index >= 0; index--) {
            Panel panel = this.panels.get(index);
            if (this.isPanelVisible(panel) && panel.isMouseOver(mouseX, mouseY)) {
               if (!panel.isDragging()) {
                  panel.mouseScrolled(mouseX, mouseY, verticalAmount);
               }
               return true;
            }
         }
      }

      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   public void renderContents(
      GuiGraphics graphics, PoseStack poseStack, int mouseX, int mouseY, float partialTick
   ) {
   }

   public void onMouseRelease(double mouseX, double mouseY, int button) {
   }

   public ArrayList<Panel> getPanels() {
      return this.panels;
   }

   public void setParentScreen(Screen screen) {
      this.parentScreen = screen;
   }

   @Override
   protected void init() {
      this.clearTooltipCache();
      int screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
      int screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
      if (this.getParentScreen() != null && !(this.getParentScreen() instanceof ClientScreen)) {
         this.getParentScreen()
            .init(screenWidth, screenHeight);
      }

      if (!this.isWorldUnavailable()) {
         this.hoverMouseX
            .setValue(
               screenWidth
                  / 2.0F
            );
         this.hoverMouseY
            .setValue(
               screenHeight
                  / 2.0F
            );
      }

      this.cancelTransientInput();
      this.guiScale = this.resolveGuiScale(
         UIModule.INSTANCE.scaleSetting.getValue()
      );
      this.closing = false;
      this.windowWasFocused = true;

      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      for (Panel panel : this.panels) {
         panel.init();
         panel.placeWithinViewport(panel.getX(), panel.getY(), screenWidth / scale, screenHeight / scale);
      }

      if (this.skipOpeningTransition) {
         this.transitionStartedNanos = System.nanoTime() - TRANSITION_DURATION_NANOS;
         this.skipOpeningTransition = false;
      } else {
         this.transitionStartedNanos = System.nanoTime();
      }
   }

   private SettingComponent<?> ownedSetting() {
      ClickGuiScreen clickGui = ClientContext.getClickGui();
      if (clickGui == null) return null;
      SettingComponent<?> editor = clickGui.getEditingSetting();
      return editor != null && this.panels.contains(editor.getPanel()) ? editor : null;
   }

   protected SettingComponent<?> focusedSetting() {
      SettingComponent<?> editor = this.ownedSetting();
      return editor == null ? null : this.validateFocusedSetting(editor);
   }

   private SettingComponent<?> validateFocusedSetting(SettingComponent<?> editor) {
      ClickGuiScreen clickGui = ClientContext.getClickGui();
      if (!this.isPanelVisible(editor.getPanel())) {
         clickGui.setEditingSetting(null);
         return null;
      }
      if (editor.editing && editor.getPanel().acceptsSettingInput(editor) && !editor.isUnavailable()) {
         return editor;
      }
      editor.editing = false;
      clickGui.setEditingSetting(null);
      return null;
   }

   /** Cancel owned drafts and pointer state without synthesizing a commit or release. */
   protected void cancelTransientInput() {
      this.pointerOwner = null;
      this.panelDragging = false;
      var gui = ClientContext.getClickGui();
      if (gui != null) {
         var capture = this.activeKeybindCapture();
         if (capture != null) capture.cancelInput();
         var editor = gui.getEditingSetting();
         if (editor != null && this.panels.contains(editor.getPanel())) {
            gui.setEditingSetting(null);
         }
      }
      for (Panel panel : this.panels) panel.cancelInput();
      this.tooltipPresentation.reset();
   }

   @Override
   public void removed() {
      this.cancelTransientInput();
      this.clearTooltipCache();
      super.removed();
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.closing) return true;
      this.escapeCloseAllowed = true;
      var capture = this.activeKeybindCapture();
      if (capture != null) {
         if (this.isPanelVisible(capture.getPanel()) && capture.captureAvailable()) {
            capture.keyPressed(event.key());
         } else {
            capture.cancelInput();
         }
         return true;
      }
      SettingComponent<?> owner = this.ownedSetting();
      if (owner != null) {
         SettingComponent<?> editor = this.validateFocusedSetting(owner);
         if (editor != null) {
            editor.keyPressed(event.key());
            if (!editor.editing && ClientContext.getClickGui().getEditingSetting()==editor) {
               ClientContext.getClickGui().setEditingSetting(null);
            }
         }
         return true; // Never reinterpret a stale editor's key as a screen shortcut.
      }

      for (int panelIndex = this.panels.size() - 1; panelIndex >= 0; panelIndex--) {
         Panel panel = this.panels.get(panelIndex);
         if (this.isPanelVisible(panel)) panel.keyPressed(event.key());
      }

      if (event.key() == GLFW.GLFW_KEY_ESCAPE && this.escapeCloseAllowed) {
         this.closeWithTransition();
         return true;
      }

      return false;
   }

   @Override
   public void onClose() {
      super.onClose();
      CursorType.STANDARD.apply();
   }

   @Override
   public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      UIModule uiModule = getUiModule();
      if (uiModule == null) {
         return;
      }
      BlurModule blurModule = getBlurModule();
      float transitionOpacity = this.getTransitionOpacity();
      PoseStack poseStack = GuiProjectionUtils.toPoseStack(graphics);
      this.hoverMouseX
         .setTarget(mouseX);
      this.hoverMouseY
         .setTarget(mouseY);
      float hoverX = this.hoverMouseX
         .updateAndGet();
      float hoverY = this.hoverMouseY
         .updateAndGet();
      poseStack.translate(
         0.0F,
         0.0F,
         SCREEN_CONTENT_DEPTH
      );
      cursor.apply();
      cursor = CursorType.STANDARD;
      if (this.winterSeason && !UiMotionPolicy.isReducedMotion()) {
         this.seasonalParticles.removeIf(SnowflakeParticle::isExpired);
         if (this.seasonalParticles.size() < MAX_SEASONAL_PARTICLES) {
            this.seasonalParticles.add(new SnowflakeParticle());
         }
      }

      try {
         RenderUtils.setRenderColor(
            1.0F,
            1.0F,
            1.0F,
            transitionOpacity
         );
         float scale = (float)GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
         GuiScaleUtils.applyGuiScale(this.guiScale);
         poseStack.scale(
         scale,
         scale,
         1.0F
      );
      mouseX = (int)(mouseX / scale);
      mouseY = (int)(mouseY / scale);
      hoverX /= scale;
      hoverY /= scale;
      this.tooltipText = "";
      // Sample all category geometry before any backdrop or pointer query.
      for (Panel panel : this.panels) {
         if (panel instanceof ModuleCategoryPanel category && this.isPanelVisible(panel)) {
            category.prepareCategoryFrame();
         }
      }
      for (Panel panel : this.panels) {
         if (this.isPanelVisible(panel)) panel.updateDragPosition(mouseX, mouseY);
      }
      this.renderBackgroundOverlay(poseStack);
      if (uiModule.aeroSetting.getValue()) {
         this.renderAeroPanels(poseStack);
      }

      float blurStrength = blurModule == null ? 0.0F : blurModule.getRadius() * transitionOpacity;
      if (!this.isClosing()
         && blurModule != null
         && blurModule.isToggled()
         && dev.schizo.client.render.BlurWorkPolicy.hasEffectiveRadius(blurStrength)
         && this.hasVisibleBlurMask()) {
         GuiDrawUtils.flush();
         MaskShaderRenderer.renderBlur(
            () -> {
               for (Panel blurPanel : this.getPanels()) {
                  if (!this.isPanelVisible(blurPanel) || !dev.schizo.client.render.BlurWorkPolicy.hasMaskArea(
                     blurPanel.getWidth(), blurPanel.getVisibleHeight())) continue;
                  GuiDrawUtils.fillRect(
                     poseStack,
                     blurPanel.getX(),
                     blurPanel.getY(),
                     blurPanel.getX()
                        + blurPanel.getWidth(),
                     blurPanel.getY()
                           + blurPanel.getVisibleHeight(),
                     -1
                  );
               }

               GuiDrawUtils.flush();
            },
            blurStrength
         );
      }

      if (this.winterSeason && !UiMotionPolicy.isReducedMotion()) {
         for (SnowflakeParticle particle : this.seasonalParticles) {
            particle.render(poseStack);
         }
      }

      boolean exclusive = this.usesExclusivePanelPointer();
      Panel hoverOwner = exclusive ? this.resolvePanelPointer(mouseX, mouseY) : null;
      for (Panel panel : this.panels) {
         if (!this.isPanelVisible(panel)) continue;
         boolean receivesPointer = !exclusive || panel == hoverOwner;
         double panelMouseX = receivesPointer ? mouseX : -1;
         double panelMouseY = receivesPointer ? mouseY : -1;
         if (panel instanceof ModuleCategoryPanel category) {
            category.drawPreparedCategoryFrame(poseStack, panelMouseX, panelMouseY);
         } else {
            panel.render(poseStack, panelMouseX, panelMouseY);
         }
      }

      this.prepareTooltip(mouseX,mouseY);
      float tooltipAlpha = this.tooltipPresentation.opacity(this.tooltipText, System.nanoTime(),
         this.closing || this.panelDragging || this.hasPanelPointerCapture(), UiMotionPolicy.isReducedMotion(),
          uiModule.getAnimationSpeed());
      float lineHeight = Math.max(1F, FontRenderer.INSTANCE.getHeight() + 2F);
      var tooltip = tooltipAlpha > 0 ? this.resolveTooltip(lineHeight) : null;
      if (tooltip != null && !tooltip.lines().isEmpty()) {
         GuiDrawUtils.flush();
         var lines = tooltip.lines();
         float tooltipWidth = tooltip.width() + 2 * TOOLTIP_PAD;
         float tooltipHeight = lineHeight * lines.size() + 2 * TOOLTIP_PAD;
         float viewportWidth = GuiScaleUtils.getScaledWidth();
         float viewportHeight = GuiScaleUtils.getScaledHeight();
         float left = ScreenTooltipLayout.pointerStart(mouseX, hoverX, tooltipWidth, viewportWidth, 12F, 8F);
         float top = ScreenTooltipLayout.pointerStart(mouseY, hoverY, tooltipHeight, viewportHeight, 10F, 8F);
         float right = left + tooltipWidth, bottom = top + tooltipHeight;
         Color accent = uiModule.colorSetting.getValue();
         poseStack.pushPose();
         try {
            poseStack.translate(0.0F, 0.0F, TOOLTIP_BACKGROUND_DEPTH);
            GuiDrawUtils.fillRect(poseStack, left, top, right, bottom,
               ColorUtils.withAlpha(TOOLTIP_SURFACE, Math.round(TOOLTIP_SURFACE.getAlpha() * tooltipAlpha)));
            GuiDrawUtils.drawRectOutline(poseStack, left, top, right - 1, bottom - 1,
               ColorUtils.withAlpha(TOOLTIP_EDGE, Math.round(TOOLTIP_EDGE.getAlpha() * tooltipAlpha)));
            GuiDrawUtils.fillRect(poseStack, left + 1, top + 1, left + 2, bottom - 1,
               ColorUtils.withAlpha(accent, Math.round(accent.getAlpha() * tooltipAlpha)));
            GuiDrawUtils.flush();
            for (int i = 0; i < lines.size(); i++) {
               Color color = i == 0 ? Color.WHITE : TOOLTIP_DETAIL;
               FontRenderer.INSTANCE.drawWithoutShadow(poseStack, lines.get(i),
                  left + TOOLTIP_PAD, top + TOOLTIP_PAD + lineHeight * i,
                  ColorUtils.withAlpha(color, Math.round(255 * tooltipAlpha)));
            }
            this.lastHoverNanos = System.nanoTime();
         } finally {
            poseStack.popPose();
         }
      } else if (this.lastHoverNanos != 0L
         && System.nanoTime() - this.lastHoverNanos > 750_000_000L) {
         this.lastHoverNanos = 0L;
      }

      this.renderContents(graphics, poseStack, mouseX, mouseY, partialTick);
         GuiDrawUtils.flush();
      } finally {
         RenderUtils.setRenderColor(
            1.0F,
            1.0F,
            1.0F,
            1.0F
         );
         GuiScaleUtils.restoreGuiScale();
         poseStack.translate(
            0.0F,
            0.0F,
            -SCREEN_CONTENT_DEPTH
         );
      }
   }

   public void open() {
      if (ClientAccess.schizoMinecraft.screen == this) return;
      if (ClientAccess.schizoMinecraft.screen instanceof ClientScreen previousScreen) {
         this.setParentScreen(
            previousScreen.parentScreen
         );
         previousScreen.setParentScreen(null);
         this.skipOpeningTransition = true;
      } else {
         this.setParentScreen(
            ClientAccess.schizoMinecraft.screen
         );
      }

      ClientAccess.schizoMinecraft.setScreen(this);
   }

   public void closeWithTransition() {
      if (this.closing || ClientAccess.schizoMinecraft.screen != this) return;
      long now = System.nanoTime();
      float opacity = UiMotionPolicy.isReducedMotion() ? 1F :
         ScreenTransitionTiming.opacity(now, this.transitionStartedNanos, TRANSITION_DURATION_NANOS, false);
      this.transitionStartedNanos = ScreenTransitionTiming.closingStart(now, TRANSITION_DURATION_NANOS, opacity);
      // Publish before callbacks: disabling UIModule can re-enter this method.
      this.closing = true;
      this.cancelTransientInput();
      if (!(this.parentScreen instanceof ClickGuiScreen) && UIModule.INSTANCE.isToggled()) {
         UIModule.INSTANCE.toggle();
      }
   }

   public void resetPanelPositions() {
      this.resetSeasonalParticles();
      this.panels
         .sort(
            Comparator.comparing(
               (Object panelEntry) -> panelEntry instanceof ModuleCategoryPanel categoryPanel
                  ? categoryPanel.category.ordinal()
                  : 100
            )
         );
      int panelX = PANEL_START_X;

      for (Panel panel : this.panels) {
         panel.setX(
            panelX
         );
         panel.setY(PANEL_START_Y);
         panelX += panel.getWidth()
            + PANEL_GAP;
      }
   }

   private boolean hasVisibleBlurMask() {
      for (Panel panel : this.getPanels()) {
         if (this.isPanelVisible(panel) && dev.schizo.client.render.BlurWorkPolicy.hasMaskArea(
            panel.getWidth(), panel.getVisibleHeight())) return true;
      }
      return false;
   }

   public void renderAeroPanels(PoseStack poseStack) {
      UIModule uiModule = getUiModule();
      if (uiModule == null) {
         return;
      }
      int textureAlpha = RenderUtils.getRenderColor()[3]
         / (2);
      int textureColor = ARGB.color(textureAlpha, -1);

      for (Panel panel : this.getPanels()) {
         if (!this.isPanelVisible(panel)) continue;
         int outlinePadding = uiModule.lineSetting.getValue() ? 2 : 0;
         int panelX = panel.getX();
         int panelY = panel.getY();
         float expansion = panel.getExpansionValue();
         float contentHeight = panel.getHeight()
            - panel.getHeaderHeight();
         float panelWidth = panel.getWidth();
         if (uiModule.lineSetting.getValue()) {
            panelX--;
            panelY--;
            panelWidth += 2.0F;
         } else {
            contentHeight -= outlinePadding;
         }

         contentHeight *= expansion;
         poseStack.pushPose();
         try {
            poseStack.translate(panelX, panelY, 0.0F);
            ScissorStack.push(
               panelX,
               panelY,
               (int)panelWidth,
               (int)Math.floor(
                  panel.getHeaderHeight()
                     + contentHeight
                     + outlinePadding
               )
            );
            try {
               GuiDrawUtils.drawTexture(
                  poseStack,
                  AERO_TEXTURE,
                  (int)(
                     -300.0F + panelX / 3.0F
                  ),
                  0,
                  0.0F,
                  0.0F,
                  600,
                  450,
                  600,
                  450,
                  textureColor
               );
               RenderUtils.getEntityBuffers().endBatch();
            } finally {
               ScissorStack.pop();
            }
         } finally {
            poseStack.popPose();
         }
      }
   }

   public void renderBackgroundOverlay(PoseStack poseStack) {
      GuiDrawUtils.fillRect(
         poseStack,
         0.0F,
         0.0F,
         GuiScaleUtils.getScaledWidth(),
         GuiScaleUtils.getScaledHeight(),
         UIModule.INSTANCE.tintSetting.getValue()
      );
      GuiDrawUtils.fillVerticalGradient(
         poseStack,
         0.0F,
         0.0F,
         GuiScaleUtils.getScaledWidth(),
         GuiScaleUtils.getScaledHeight(),
         ColorUtils.toArgb(
            UIModule.INSTANCE.gradientColorSetting.getValue(), 0
         ),
         (UIModule.INSTANCE.gradientColorSetting.getValue())
            .hashCode()
      );
      GuiDrawUtils.flush(false);
   }

}
