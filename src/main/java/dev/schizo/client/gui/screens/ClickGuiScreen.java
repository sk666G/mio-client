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
import dev.schizo.client.gui.panels.GamePanel;
import dev.schizo.client.gui.panels.ModuleCategoryPanel;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.gui.components.SettingComponent;
import dev.schizo.client.gui.components.KeybindComponent;
import dev.schizo.client.config.ModulePresetCodec;
import dev.schizo.client.render.TextUtils;
import dev.schizo.client.utils.ElapsedTimer;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.managers.ConfigurationManager;
import dev.schizo.client.render.GuiScaleUtils;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.Keybind;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.mixin.EditBoxSelectionAccessor;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class ClickGuiScreen extends ClientScreen implements ClientAccess {
   public static final int FLOATING_BOTTOM_MARGIN = 8;
   private static final Color BAR_EDGE = new Color(65, 65, 69, 220);
   private static final Color BAR_MUTED = new Color(170, 170, 174);
   private static final int SEARCH_TEXT_INSET = 28;
   private final FloatingBarCache barCache = new FloatingBarCache();
   private final DiscreteKeyLatch discreteKeys = new DiscreteKeyLatch();
   private static final Color BAR_SURFACE = new Color(24, 24, 27, 245);
   private final dev.schizo.client.utils.FloatAnimation searchFocus = new dev.schizo.client.utils.FloatAnimation();
   private final ClickGuiSearchText.WindowCache searchWindowCache = new ClickGuiSearchText.WindowCache();
   private static final dev.schizo.client.utils.FloatAnimation.Curve BAR_EASING = t -> t * t * (3 - 2 * t);

   private ClickGuiSearchText.Window searchWindow(String query, int caret, float width, FontRenderer font) {
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      return this.searchWindowCache.resolve(query, caret, width, identity, font::getWidth);
   }
   private boolean positionsInitialized;
   private boolean searchViewportActive;
   private Panel selectedPanel;

   private static final int[] GAME_PANEL_UNLOCK_SEQUENCE = {
      GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_UP,
      GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_DOWN,
      GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
      GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT,
      GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_A
   };

   private SettingComponent<?> editingSetting = null;
   private KeybindComponent keybindCapture;
   private ModuleComponent keyboardFocus;
   private dev.schizo.client.gui.GuiElement keyboardSetting;
   private int secretSequenceIndex = 0;
   private boolean gamePanelUnlocked;
   private boolean searchCursorVisible;
   private final ElapsedTimer searchCursorTimer = new ElapsedTimer();
   public EditBox searchBox;
   private String searchCompletion;
   private String normalizedSearchQuery = "";
   public List openModuleComponents = new ArrayList();

   private void handleSecretSequence(int keyCode) {
      if (!this.gamePanelUnlocked
         && GAME_PANEL_UNLOCK_SEQUENCE[this.secretSequenceIndex]
            == keyCode) {
         this.secretSequenceIndex++;
         if (this.secretSequenceIndex
            == GAME_PANEL_UNLOCK_SEQUENCE.length) {
            try {
               Path markerPath = ConfigurationManager.GAME_PANEL_UNLOCK_MARKER_PATH;
               markerPath.toFile().createNewFile();
               java.nio.file.attribute.DosFileAttributeView dos = Files.getFileAttributeView(
                  markerPath, java.nio.file.attribute.DosFileAttributeView.class, LinkOption.NOFOLLOW_LINKS
               );
               if (dos != null) {
                  try {
                     dos.setHidden(true);
                  } catch (UnsupportedOperationException unavailable) {

                  }
               }
            } catch (IOException unlockFailure) {
               ClientAccess.logger.warn("Could not persist game panel unlock state", unlockFailure);
            }

            this.gamePanelUnlocked = true;
            this.secretSequenceIndex = 0;
            this.addGamePanel();
         }
      } else {
         this.secretSequenceIndex = 0;
      }
   }

   private static boolean isControlDown() {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
         || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
   }

   private static boolean isShiftDown() {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
         || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
   }

   private void restartSearchCaret() {
      this.searchCursorVisible = true;
      this.searchCursorTimer.reset();
   }

   private void handleFocusedSearchKey(KeyEvent event) {
      int keyCode = event.key();
      if (keyCode == GLFW.GLFW_KEY_ESCAPE
         || (keyCode == GLFW.GLFW_KEY_F && isControlDown())) {
         this.clearSearch();
         return;
      }

      String searchText = this.searchBox.getValue();
      switch (keyCode) {
         case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
            String completedSearch = TextUtils.normalizeKeyboardLayout(searchText + this.searchCompletion);
            if (!completedSearch.isEmpty()) {
               boolean foundModule = false;
               for (Panel panel : this.panels) {
                  for (Object childEntry : panel.getChildren()) {
                     if (childEntry instanceof ModuleComponent moduleComponent
                        && moduleComponent.getModule().getName().equalsIgnoreCase(completedSearch)) {
                        foundModule = this.revealModule(moduleComponent.getModule());
                        break;
                     }
                  }
                  if (foundModule) {
                     break;
                  }
               }
            }
            this.reset();
         }
         case GLFW.GLFW_KEY_TAB -> {
            var selection = ClickGuiSearchText.selection(searchText.length(), this.searchBox.getCursorPosition(),
               ((EditBoxSelectionAccessor)this.searchBox).schizo$getSelectionAnchor());
            if (!this.searchCompletion.isEmpty() && ClickGuiSearchText.canAcceptCompletion(searchText.length(), selection)) {
               this.searchBox.setValue(TextUtils.normalizeKeyboardLayout(searchText + this.searchCompletion));
               this.searchBox.moveCursorToEnd(false);
               this.restartSearchCaret();
            }
         }
         default -> {
            if (this.searchBox.keyPressed(event)) this.restartSearchCaret();
         }
      }
   }

   private String getSearchCursor() {
      if (this.searchCursorTimer
         .hasElapsed(500L)) {
         this.searchCursorVisible = !this.searchCursorVisible;
         this.searchCursorTimer
            .reset();
      }

      return this.searchCursorVisible ? "_" : "";
   }

   private void handlePresetPaste(int keyCode) {
      if (isControlDown() && keyCode == GLFW.GLFW_KEY_V) {
         ModulePresetCodec presetCodec = ClientContext.configurationManager
            .getModulePresetCodec();

         try {
            ModulePresetCodec.DecodedPreset decodedPreset = presetCodec.decode(
               ClientAccess.schizoMinecraft.keyboardHandler.getClipboard()
            );
            ModuleImportConfirmationScreen presetScreen = new ModuleImportConfirmationScreen(
               ClientContext.getClickGui(),
               decodedPreset.module(),
               decodedPreset.json()
            );
            presetScreen.open();
         } catch (Exception pasteException) {
            ClientAccess.logger.warn("Could not import module preset from clipboard", pasteException);
         }
      }
   }

   public String getNormalizedSearchQuery() {
      return this.normalizedSearchQuery;
   }

   public EditBox getSearchBox() {
      return this.searchBox;
   }

   public SettingComponent<?> getEditingSetting() {
      return this.editingSetting;
   }

   public ClickGuiScreen() {
      this.gamePanelUnlocked = ConfigurationManager.GAME_PANEL_UNLOCK_MARKER_PATH
         .toFile()
         .exists();
      for (ModuleCategory category : ModuleCategory.values()) {
         if (category != ModuleCategory.HUD) this.panels.add(new ModuleCategoryPanel(category));
      }
      if (this.gamePanelUnlocked) this.addGamePanel();
      this.selectedPanel = this.panels.isEmpty() ? null : this.panels.getFirst();
   }

   @Override
   protected float resolveGuiScale(float preferredScale) {
      if (GuiScaleUtils.isAdvancedUiScaleLoaded()) return preferredScale;
      var window = ClientAccess.schizoMinecraft.getWindow();
      double base = GuiScaleUtils.calculateScaleMultiplier(1.0F);
      int requiredWidth = this.defaultRowWidth();
      float scale = ClickGuiLayout.fitScale(preferredScale, window.getGuiScaledWidth(), base, Math.max(320, requiredWidth));
      return ClickGuiLayout.fitScale(scale, window.getGuiScaledHeight(), base, 250);
   }

   @Override
   public void resetPanelPositions() {
      dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.clear();
      this.guiScale = this.resolveGuiScale(UIModule.INSTANCE.scaleSetting.getValue());
      super.resetPanelPositions();
      this.restoreFloatingPositions();
      for (Panel panel : this.panels) panel.resetScroll();
      this.positionsInitialized = true;
   }

   /** A style change reflows the layout without erasing the saved drag positions. */
   public void reflowPanelPositions() {
      if (!this.positionsInitialized) return;
      this.guiScale = this.resolveGuiScale(UIModule.INSTANCE.scaleSetting.getValue());
      super.resetPanelPositions();
      this.restoreFloatingPositions();
   }

   /** Current visible category; also useful for initialized-client QA. */
   public String getSelectedPanelName() {
      return this.selectedPanel == null ? "" : this.selectedPanel.getName();
   }

   /** Reveal the actual registered module, including its category, rather than trusting a text match. */
   public boolean revealModule(Module module) {
      if (module == null || this.searchBox == null) return false;
      for (Panel panel : this.panels) {
         for (Object child : panel.getChildren()) {
            if (child instanceof ModuleComponent component && component.getModule() == module) {
               this.searchBox.setValue(module.getName());
               // A normalized keyboard-layout query may not match every localized module name.
               if (panel instanceof ModuleCategoryPanel category && !category.hasSearchMatches()) this.clearSearch();
               this.selectPanel(panel);
               component.setOpen(true);
               this.openModuleComponents.remove(component);
               this.openModuleComponents.add(component);
               component.startSearchHighlight();
               panel.resetScroll();
               this.reset();
               return true;
            }
         }
      }
      return false;
   }

   private void selectPanel(Panel panel) {
      if (!this.panels.contains(panel)) return;
      this.selectedPanel = panel;
      if (!panel.isExpanded()) panel.setExpanded(true);
      panel.updateLayout();
   }

   private FloatingGuiBar bar() {
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      var window = ClientAccess.schizoMinecraft.getWindow();
      return this.barCache.searchGeometry((int)(window.getGuiScaledWidth() / scale), (int)(window.getGuiScaledHeight() / scale));
   }

   @Override
   protected void reset() {
      super.reset();
      this.setFocused(null);
      if (this.searchBox != null) this.searchBox.setFocused(false);
      this.syncSearchViewport();
   }

   private void clearSearch() {
      this.reset();
      this.searchBox.setValue("");
      this.searchBox.setSuggestion("");
   }

   @Override
   public void onFilesDrop(List paths) {
      PresetImportScreen.openForDroppedFiles(this, paths);
   }

   private boolean hasKeyboardOwner(ModuleComponent component) {
      return component != null && this.keyboardFocus == component && !this.closing
         && ClientAccess.schizoMinecraft.screen == this
         && this.panels.contains(component.getPanel()) && this.isPanelVisible(component.getPanel())
         && component.getPanel().canFocusModule(component)
         && this.editingSetting == null && this.keybindCapture == null
         && this.searchBox != null && !this.searchBox.isFocused();
   }

   public boolean isKeyboardFocused(ModuleComponent component) {
      return this.keyboardSetting == null && this.hasKeyboardOwner(component);
   }

   public boolean isKeyboardSettingFocused(ModuleComponent module, dev.schizo.client.gui.GuiElement child) {
      return this.keyboardSetting == child && this.hasKeyboardOwner(module) && module.canFocusSetting(child);
   }

   private void clearKeyboardFocus() {
      this.keyboardSetting = null;
      this.keyboardFocus = null;
   }

   @Override
   protected void cancelTransientInput() {
      // Window focus loss, removal and screen reinitialization must discard
      // keyboard row ownership as well as pointer and editor ownership.
      this.clearKeyboardFocus();
      super.cancelTransientInput();
   }

   private void moveSettingFocus(int direction) {
      this.keyboardSetting = ModuleKeyboardNavigation.move(this.keyboardFocus.keyboardSettings(), this.keyboardSetting, direction);
      this.revealKeyboardRow();
   }

   private void revealKeyboardRow() {
      if (this.keyboardFocus == null) return;
      var panel = this.keyboardFocus.getPanel();
      if (this.keyboardSetting != null && !this.keyboardFocus.canFocusSetting(this.keyboardSetting)) this.keyboardSetting = null;
      panel.revealModuleRow(this.keyboardFocus, this.keyboardSetting == null ? this.keyboardFocus : this.keyboardSetting);
   }

   private java.util.List<ModuleComponent> keyboardRows() {
      var rows = new java.util.ArrayList<ModuleComponent>();
      var categories = new java.util.ArrayList<ModuleCategoryPanel>();
      for (Panel panel : this.panels) {
         if (panel instanceof ModuleCategoryPanel category && panel.isExpanded() && this.isPanelVisible(panel)) categories.add(category);
      }
      categories.sort(java.util.Comparator.comparingInt(category -> category.category.ordinal()));
      for (ModuleCategoryPanel category : categories) {
         for (var child : category.getRegistry()) {
            if (child instanceof ModuleComponent row && category.canFocusModule(row)) rows.add(row);
         }
      }
      return rows;
   }

   private boolean handleModuleNavigation(int key) {
      if (this.hasPanelPointerCapture()) return false;
      boolean controlDown = isControlDown();
      if (this.keyboardFocus != null && !this.hasKeyboardOwner(this.keyboardFocus)) {
         this.clearKeyboardFocus();
         if (ModuleKeyboardNavigation.consumeInvalidatedFocusKey(key, controlDown)) return true;
      }
      if (this.keyboardSetting != null && (this.keyboardFocus == null || !this.keyboardFocus.canFocusSetting(this.keyboardSetting))) {
         this.keyboardSetting = null;
         this.revealKeyboardRow();
         if (ModuleKeyboardNavigation.consumeInvalidatedFocusKey(key, controlDown)) return true;
      }
      if (key == GLFW.GLFW_KEY_ESCAPE && this.keyboardFocus != null) {
         if (this.keyboardSetting != null) {
            this.keyboardSetting = null;
            this.revealKeyboardRow();
         } else this.clearKeyboardFocus();
         return true;
      }
      if (controlDown) return false;
      boolean shift = isShiftDown();
      if (this.keyboardSetting instanceof dev.schizo.client.gui.components.KeyboardSettingControl control) {
         switch (key) {
            case GLFW.GLFW_KEY_TAB -> this.moveSettingFocus(shift ? -1 : 1);
            case GLFW.GLFW_KEY_UP -> this.moveSettingFocus(-1);
            case GLFW.GLFW_KEY_DOWN -> this.moveSettingFocus(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE ->
               control.keyboardAction(shift ? dev.schizo.client.gui.components.KeyboardSettingControl.Action.SECONDARY :
                  dev.schizo.client.gui.components.KeyboardSettingControl.Action.ACTIVATE);
            case GLFW.GLFW_KEY_LEFT -> control.keyboardAction(dev.schizo.client.gui.components.KeyboardSettingControl.Action.DECREASE);
            case GLFW.GLFW_KEY_RIGHT -> control.keyboardAction(dev.schizo.client.gui.components.KeyboardSettingControl.Action.INCREASE);
            default -> { return false; }
         }
         if (this.keyboardFocus != null && ClientAccess.schizoMinecraft.screen == this) this.revealKeyboardRow();
         return true;
      }
      if (key == GLFW.GLFW_KEY_TAB) {
         this.moveKeyboardFocus(shift ? -1 : 1);
         return true;
      }
      if (this.keyboardFocus == null) return false;
      switch (key) {
         case GLFW.GLFW_KEY_UP -> this.moveKeyboardFocus(-1);
         case GLFW.GLFW_KEY_DOWN -> this.moveKeyboardFocus(1);
         case GLFW.GLFW_KEY_RIGHT -> {
            if (!this.keyboardFocus.isOpen()) this.keyboardFocus.toggleOpen();
            this.moveSettingFocus(1);
         }
         case GLFW.GLFW_KEY_LEFT -> {
            if (this.keyboardFocus.isOpen()) this.keyboardFocus.toggleOpen();
         }
         case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> this.keyboardFocus.toggleOpen();
         case GLFW.GLFW_KEY_SPACE -> this.keyboardFocus.activateKeyboard();
         default -> { return false; }
      }
      return true;
   }

   private void moveKeyboardFocus(int direction) {
      this.keyboardSetting = null;
      this.keyboardFocus = ModuleKeyboardNavigation.move(this.keyboardRows(), this.keyboardFocus, direction);
      if (this.keyboardFocus == null) return;
      Panel panel = this.keyboardFocus.getPanel();
      this.selectedPanel = panel;
      // Raise the focused category in memory; no persistent position or order write.
      this.panels.remove(panel);
      this.panels.add(panel);
      panel.revealModuleHeader(this.keyboardFocus);
   }

   public KeybindComponent getKeybindCapture() { return keybindCapture; }

   public void clearKeybindCapture(KeybindComponent owner) {
      if(keybindCapture==owner) keybindCapture=null;
   }

   public void setKeybindCapture(KeybindComponent owner) {
      if(keybindCapture==owner) return;
      setEditingSetting(null);
      keybindCapture=owner;
   }

   public void setEditingSetting(SettingComponent<?> component) {
      if(keybindCapture!=null) {
         var previous=keybindCapture;
         keybindCapture=null;
         previous.cancelInput();
      }
      var previous=this.editingSetting;
      this.editingSetting=component;
      if(previous!=null && previous!=component) previous.cancelInput();
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.syncSearchViewport();
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   @Override
   public void renderContents(GuiGraphics graphics, PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
      this.reconcileDiscreteKeys();
      this.openModuleComponents.removeIf((java.util.function.Predicate<ModuleComponent>)component -> !component.isOpen());
      if (!this.isSearchVisible()) return;
      FloatingGuiBar l = this.bar();
      FontRenderer font = FontRenderer.INSTANCE;
      Color accent = UIModule.INSTANCE.colorSetting.getValue();
      long duration = dev.schizo.client.gui.UiMotionPolicy.durationMillis(140L, UIModule.INSTANCE.getAnimationSpeed());
      this.searchFocus.setTarget(this.searchBox.isFocused(), duration);
      float focus = this.searchFocus.getValue(BAR_EASING);
      GuiDrawUtils.fillRect(poseStack, l.x(), l.searchY(), l.right(), l.searchY() + 22, BAR_SURFACE);
      GuiDrawUtils.drawRectOutline(poseStack, l.x(), l.searchY(), l.right() - 1, l.searchY() + 21, BAR_EDGE);
      if (focus > 0) GuiDrawUtils.drawRectOutline(poseStack, l.x(), l.searchY(), l.right() - 1, l.searchY() + 21,
         ColorUtils.withAlpha(accent, Math.round(180 * focus)));
      String query = this.searchBox.getValue();
      dev.schizo.client.render.ClientEmblem.draw(poseStack, l.x() + 5, l.searchY() + 3, 16,
         dev.schizo.client.render.ClientEmblem.PRIMARY);
      GuiDrawUtils.flush();
      float x = l.x() + SEARCH_TEXT_INSET;
      float y = l.searchY() + (22 - font.getHeight()) / 2.0F;
      float available = Math.max(1, l.width() - SEARCH_TEXT_INSET - 24);
      ClickGuiSearchText.Selection selection = ClickGuiSearchText.selection(query.length(), this.searchBox.getCursorPosition(),
         ((EditBoxSelectionAccessor)this.searchBox).schizo$getSelectionAnchor());
      int caret = ClickGuiSearchText.boundary(query, selection.caret());
      var visible = this.searchWindow(query, caret, available - 5, font);
      int start = visible.start(), end = visible.end();
      if (query.isEmpty() && !this.searchBox.isFocused()) {
         String hint = FloatingBarCache.searchHint(available, font::getWidth);
         if (!hint.isEmpty()) font.drawWithoutShadow(poseStack, hint, x, y, BAR_MUTED);
      } else {
         if (this.searchBox.isFocused() && selection.start() != selection.end()) {
            int left = Math.max(start, Math.min(end, ClickGuiSearchText.boundary(query, selection.start())));
            int right = Math.max(start, Math.min(end, ClickGuiSearchText.boundary(query, selection.end())));
            if (left < right) {
               GuiDrawUtils.fillRect(poseStack, x + ClickGuiSearchText.prefixWidth(query, start, left, font::getWidth), y - 1,
                  x + ClickGuiSearchText.prefixWidth(query, start, right, font::getWidth), y + font.getHeight() + 1, ColorUtils.withAlpha(accent, 100));
               GuiDrawUtils.flush();
            }
         }
         String visibleQuery = visible.text();
         font.drawWithoutShadow(poseStack, visibleQuery, x, y, Color.WHITE);
         if (this.searchBox.isFocused() && ClickGuiSearchText.canPreviewCompletion(query.length(), visible, selection)
            && !this.searchCompletion.isEmpty()
            && font.getWidth(visibleQuery + this.searchCompletion) <= available) {
            font.drawWithoutShadow(poseStack, this.searchCompletion, x + font.getWidth(visibleQuery), y, BAR_MUTED);
         }
         if (this.searchBox.isFocused() && !this.getSearchCursor().isEmpty() && selection.start() == selection.end()) {
            float caretX = x + ClickGuiSearchText.prefixWidth(query, start, Math.min(end, caret), font::getWidth);
            GuiDrawUtils.fillRect(poseStack, caretX, y, caretX + 1, y + font.getHeight(), accent);
         }
      }
      if (!query.isEmpty()) {
         font.drawWithoutShadow(poseStack, "X", l.right() - 20, y, BAR_MUTED);
      }
      boolean freePointer = !this.hasPanelPointerCapture();
      if (freePointer && l.searchHit(mouseX, mouseY)) ClientScreen.cursor =
         !query.isEmpty() && mouseX >= l.right() - 28 ? dev.schizo.client.gui.CursorType.POINTER : dev.schizo.client.gui.CursorType.INPUT;
      GuiDrawUtils.flush();
   }

   public boolean isSearchVisible() {
      return this.searchBox != null && (this.searchBox.isFocused() || !this.searchBox.getValue().isEmpty());
   }

   public void openSearch() {
      this.setEditingSetting(null);
      this.clearKeyboardFocus();
      this.setInitialFocus(this.searchBox);
      this.restartSearchCaret();
      this.syncSearchViewport();
   }

   /** Utilities remain available by Ctrl+1 through Ctrl+6, not permanent chrome. */
   public void openUtility(int tool) {
      this.setEditingSetting(null);
      this.reset();
      switch (tool) {
         case 0 -> this.openStudioChild(ClientContext.getHudEditor());
         case 1 -> this.openStudioChild(new PerformanceCenterScreen());
         case 2 -> ClientAccess.schizoMinecraft.setScreen(new ExpeditionScreen(this, 2));
         case 3 -> ClientAccess.schizoMinecraft.setScreen(new HealthCenterScreen(this));
         case 4 -> ClientAccess.schizoMinecraft.setScreen(new ThemeStudioScreen(this));
         case 5 -> ClientAccess.schizoMinecraft.setScreen(new QuickAccessScreen(this));
         default -> throw new IllegalArgumentException("Invalid utility");
      }
   }

   public double panelBottom() {
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      double idleBottom = Math.max(0, ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight() / scale - FLOATING_BOTTOM_MARGIN);
      return this.isSearchVisible() ? Math.max(0, Math.min(idleBottom, this.bar().searchY() - 2)) : idleBottom;
   }

   /** Leave room for a scrollable category body while the temporary search strip is present. */
   public double panelPositionBottom(Panel panel) {
      double bottom = this.panelBottom();
      if (this.isSearchVisible() && panel instanceof ModuleCategoryPanel) {
         return Math.max(0, bottom - Math.max(24, panel.getHeaderHeight() + 1));
      }
      return bottom;
   }

   /** Reproject saved positions on visibility transitions without changing persistent layout or z-order. */
   private void syncSearchViewport() {
      boolean active = this.isSearchVisible();
      if (!this.positionsInitialized || active == this.searchViewportActive) return;
      this.searchViewportActive = active;
      for (Panel panel : this.panels) {
         if (!panel.isDragging()) {
            var saved = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.get(floatingId(panel));
            double span = this.positionSpanY(panel);
            panel.setY(saved == null ? ClickGuiLayout.clampCoordinate(PANEL_START_Y, span) : saved.restoreY(span));
         }
         panel.updateLayout();
      }
   }

   @Override
   protected void prepareTooltip(int mouseX, int mouseY) {
      if (this.hasPanelPointerCapture() || this.closing || this.searchBox == null
         || !UIModule.INSTANCE.descriptionsSetting.getValue()) return;
      var bar = this.bar();
      if (this.isSearchVisible() && bar.searchHit(mouseX, mouseY) && !this.searchBox.getValue().isEmpty()
         && mouseX >= bar.right() - 28) this.setTooltipText("Clear search");
   }

   @Override
   protected boolean usesExclusivePanelPointer() { return true; }

   @Override
   protected boolean isPanelPointerObscured(double x, double y) { return this.isSearchVisible() && this.bar().searchHit(x, y); }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.closing) return false;
      this.syncSearchViewport();
      if (this.hasPanelPointerCapture()) return true;
      if (this.routeKeybindMouseCapture(event.button())) return true;
      this.clearKeyboardFocus();
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      double x = event.x() / scale, y = event.y() / scale;
      FloatingGuiBar l = this.bar();
      if (this.isSearchVisible() && l.searchHit(x, y)) {
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (x >= l.right() - 28 && !this.searchBox.getValue().isEmpty()) this.clearSearch();
            else {
               boolean extendSelection = this.searchBox.isFocused() && event.hasShiftDown();
               this.openSearch();
               String query = this.searchBox.getValue();
               FontRenderer font = FontRenderer.INSTANCE;
               var visible = this.searchWindow(query, this.searchBox.getCursorPosition(), Math.max(1, l.width() - SEARCH_TEXT_INSET - 24) - 5, font);
               int offset = ClickGuiSearchText.caretAt(visible, query, x - l.x() - SEARCH_TEXT_INSET, font::getWidth, -1);
               if (offset >= 0) {
                  this.searchBox.moveCursorTo(offset, extendSelection);
                  this.restartSearchCaret();
               }
            }
         }
         return true;
      }
      for (int i = this.panels.size() - 1; i >= 0; i--) {
         Panel panel = this.panels.get(i);
         if (!panel.isMouseOverHeader(x, y) && !panel.isMouseOver(x, y)) continue;
         this.selectedPanel = panel;
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && panel.isMouseOverHeader(x, y) && !panel.isDocked()) {
            boolean handled = super.mouseClicked(event, doubleClick);
            dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.setCollapsed(floatingId(panel), !panel.isExpanded());
            return handled;
         }
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && this.editingSetting == null) {
            var component = panel.findVisibleModuleAt(x, y);
            if (component != null) {
               this.reset();
               this.minecraft.setScreen(new ModuleInspectorScreen(this, component.getModule()));
               return true;
            }
         }
         break;
      }
      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      this.syncSearchViewport();
      if (this.hasPanelPointerCapture()) return true;
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      if (this.isSearchVisible() && this.bar().searchHit(mouseX / scale, mouseY / scale)) return true;
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   /** Coordinates retained for existing runtime QA callers. */
   public double studioToolX(int index) {
      if (index < 0 || index >= FloatingGuiBar.TOOL_COUNT) throw new IllegalArgumentException("Invalid tool");
      FloatingGuiBar l = this.bar();
      return l.toolX(index) + l.toolWidth() / 2.0D;
   }

   public double studioToolY() {
      return this.bar().toolsY() + 10.0D;
   }

   public double searchBarX() { return this.bar().x() + SEARCH_TEXT_INSET + 2; }
   public double searchBarY() { return this.bar().searchY() + 10; }

   private void openStudioChild(ClientScreen child) {
      child.setParentScreen(this);
      ClientAccess.schizoMinecraft.setScreen(child);
   }

   @Override
   public void init() {
      this.reconcileDiscreteKeys();
      this.clearKeyboardFocus();
      super.resetPanelPositions();
      this.positionsInitialized = true;
      super.init();
      this.searchBox = null;
      this.normalizedSearchQuery = "";
      this.restoreFloatingPositions();
      this.searchWindowCache.clear();
      this.searchFocus.setValue(0);
      this.searchCompletion = "";
      this.normalizedSearchQuery = "";
      this.searchBox = new EditBox(
         ClientAccess.schizoMinecraft.font,
         7,
         -100,
         100,
         9,
         Component.literal("Search")
      );
      this.searchBox.setVisible(true);
      this.searchBox.setEditable(true);
      this.searchBox
         .setMaxLength(64);
      this.searchBox
         .setResponder(
            searchText -> {
               String normalizedQuery = TextUtils.normalizeKeyboardLayout(searchText);
               this.normalizedSearchQuery = normalizedQuery;
               this.clearKeyboardFocus();
               this.syncSearchViewport();
               for (Panel panel : this.panels) panel.resetScroll();
               if (!normalizedQuery.isEmpty()) {
                  Panel exactMatch = null;
                  for (Panel candidate : this.panels) {
                     for (Object entry : candidate.getChildren()) {
                        if (entry instanceof ModuleComponent component
                           && component.getModule().getName().equalsIgnoreCase(normalizedQuery)) {
                           exactMatch = candidate;
                           break;
                        }
                     }
                     if (exactMatch != null) break;
                  }
                  if (exactMatch != null) {
                     this.selectPanel(exactMatch);
                  } else if (!(this.selectedPanel instanceof ModuleCategoryPanel selected) || !selected.hasSearchMatches()) {
                     for (Panel candidate : this.panels) {
                        if (candidate instanceof ModuleCategoryPanel category && category.hasSearchMatches()) {
                           this.selectPanel(candidate);
                           break;
                        }
                     }
                  }
                  for (Object moduleEntry : (List)ClientContext.moduleRegistry.getRegistry()) {
                     Module module = (Module)moduleEntry;
                     if (module instanceof HUDModule || module instanceof HudWidgetModule) {
                        continue;
                     }
                     String suffix = ClickGuiSearchText.completionSuffix(module.getName(), normalizedQuery);
                     if (suffix != null) {
                        this.searchCompletion = suffix;
                        return;
                     }
                  }
               }

               this.searchCompletion = "";
            }
         );
      this.addRenderableWidget(this.searchBox);
   }

   private void reconcileDiscreteKeys() {
      long window = ClientAccess.schizoMinecraft.getWindow().handle();
      this.discreteKeys.reconcile(key -> GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS);
   }

   @Override
   public boolean keyReleased(KeyEvent event) {
      boolean consumed = this.discreteKeys.release(event.key());
      return consumed || super.keyReleased(event);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.closing) {
         return true;
      }
      this.syncSearchViewport();
      int key = event.key();
      if (this.discreteKeys.blocks(key)) return true;
      if (this.getKeybindCapture() != null) {
         if (key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_LAST) this.discreteKeys.hold(key);
         return super.keyPressed(event);
      }
      boolean textFocused = this.searchBox.isFocused() || this.editingSetting != null;
      if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE
         || (!textFocused && key == GLFW.GLFW_KEY_SPACE)) {
         this.discreteKeys.hold(key);
      }
      if (this.searchBox.isFocused()) {
         this.handleFocusedSearchKey(event);
         return true;
      }
      boolean moduleLevel = this.keyboardSetting == null;
      if (this.editingSetting == null && this.handleModuleNavigation(key)) {
         if (moduleLevel && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) this.discreteKeys.hold(key);
         return true;
      }
      if (!this.searchBox.getValue().isEmpty() && event.key() == GLFW.GLFW_KEY_ESCAPE && this.editingSetting == null) {
         this.clearSearch();
         return true;
      }

      if (this.editingSetting == null && !this.hasPanelPointerCapture() && isControlDown()) {
         if (key == GLFW.GLFW_KEY_F) {
            this.openSearch();
            return true;
         }
         if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_6) {
            this.discreteKeys.hold(key);
            this.openUtility(key - GLFW.GLFW_KEY_1);
            return true;
         }
      }
      if (super.keyPressed(event)) {
         return true;
      }
      Keybind toggleKeybind = UIModule.INSTANCE.getKeybind();
      if (toggleKeybind.code()
            == event.key()
         && !toggleKeybind.mouse()
         && this.escapeCloseAllowed
         && !this.searchBox.isFocused()) {
         this.closeWithTransition();
         return true;
      } else {
         this.handleSecretSequence(event.key());
         this.handlePresetPaste(event.key());
         return true;
      }
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      if (this.discreteKeys.blocks(GLFW.GLFW_KEY_SPACE) && " ".equals(event.codepointAsString())) return true;
      if (this.closing) {
         return true;
      }
      if (this.searchBox.isFocused()) {
         if (this.searchBox.charTyped(event)) this.restartSearchCaret();
         return true;
      }
      return super.charTyped(event);
   }

   public void addGamePanel() {
      GamePanel gamePanel = new GamePanel();
      this.panels.add(gamePanel);
      if (this.positionsInitialized) {
         int x = PANEL_START_X;
         for (Panel panel : this.panels) if (panel != gamePanel) x += panel.getWidth() + PANEL_GAP;
         this.restoreFloatingPosition(gamePanel, x, this.defaultRowWidth());
      }
   }

   private static String floatingId(Panel panel) {
      return panel instanceof ModuleCategoryPanel category ? category.category.name() : "GAME";
   }

   private double positionSpanX(Panel panel) {
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      return Math.max(0, ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth() / scale - panel.getWidth());
   }

   private double positionSpanY(Panel panel) {
      return Math.max(0, this.panelPositionBottom(panel) - panel.getHeaderHeight());
   }

   private int defaultRowWidth() {
      int width = 2 * PANEL_START_X;
      for (Panel panel : this.panels) width += panel.getWidth() + PANEL_GAP;
      return width;
   }

   private void restoreFloatingPosition(Panel panel, int nominalX, int rowWidth) {
      var saved = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.get(floatingId(panel));
      if (saved != null) {
         panel.setX(saved.restoreX(this.positionSpanX(panel)));
         panel.setY(saved.restoreY(this.positionSpanY(panel)));
      } else {
         double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
         double viewportWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth() / scale;
         panel.setX(ClickGuiLayout.defaultX(nominalX, panel.getWidth(), rowWidth, viewportWidth));
         panel.setY(ClickGuiLayout.clampCoordinate(PANEL_START_Y, this.positionSpanY(panel)));
      }
      panel.restoreExpanded(!dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.isCollapsed(floatingId(panel)));
      for (Object child : panel.getChildren()) {
         if (child instanceof ModuleComponent component) component.synchronizeLayoutHeight();
      }
      panel.updateLayout();
   }

   private void restoreFloatingPositions() {
      this.searchViewportActive = this.isSearchVisible();
      // Every caller has just reset the canonical category order. Restore geometry
      // before applying saved z-order so unsaved defaults do not move on restart.
      int rowWidth = this.defaultRowWidth();
      int nominalX = PANEL_START_X;
      for (Panel panel : this.panels) {
         this.restoreFloatingPosition(panel, nominalX, rowWidth);
         nominalX += panel.getWidth() + PANEL_GAP;
      }
      var order = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.order();
      this.panels.sort(java.util.Comparator.comparingInt(panel -> order.indexOf(floatingId(panel))));
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.closing) return true;
      Panel dragged = null;
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         for (Panel panel : this.panels) {
            if (panel.isDragging()) {
               dragged = panel;
               break;
            }
         }
         if (dragged != null) {
            double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
            double spanX = this.positionSpanX(dragged), spanY = this.positionSpanY(dragged);
            var position = ClickGuiLayout.releasePosition(dragged.getX(), dragged.getY(), event.x(), event.y(),
               scale, dragged.dragOffsetX, dragged.dragOffsetY, spanX, spanY);
            dragged.setX(position.x());
            dragged.setY(position.y());
            dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.commitDrag(floatingId(dragged),
               dragged.getX(), dragged.getY(), spanX, spanY,
               this.panels.stream().map(ClickGuiScreen::floatingId).toList());
            dragged.updateLayout();
         }
      }
      return super.mouseReleased(event);
   }

   @Override
   public void closeWithTransition() {
      if (this.closing || ClientAccess.schizoMinecraft.screen != this) return;
      this.clearKeyboardFocus();
      super.closeWithTransition();
      ClientContext.configurationManager.saveAsyncSnapshot();
   }

   public boolean isGamePanelUnlocked() {
      return this.gamePanelUnlocked;
   }

}
