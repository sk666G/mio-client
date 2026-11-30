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
   private static final String[] TOOL_LABELS = {"HUD", "Performance", "Profiles", "Health", "Themes", "Quick access"};
   private static final String[] SHORT_TOOL_LABELS = {"HUD", "Perf", "Rules", "Health", "Theme", "Quick"};
   private static final Color BAR_EDGE = new Color(65, 65, 69, 220);
   private static final Color BAR_MUTED = new Color(170, 170, 174);
   private boolean positionsInitialized;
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
            if (!this.searchCompletion.isEmpty()) {
               this.searchBox.setValue(TextUtils.normalizeKeyboardLayout(searchText + this.searchCompletion));
               this.searchBox.moveCursorToEnd(false);
            }
         }
         default -> this.searchBox.keyPressed(event);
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
      int requiredWidth = 20;
      for (Panel panel : this.panels) requiredWidth += panel.getWidth() + 3;
      float scale = ClickGuiLayout.fitScale(preferredScale, window.getGuiScaledWidth(), base, Math.max(320, requiredWidth));
      return ClickGuiLayout.fitScale(scale, window.getGuiScaledHeight(), base, 250);
   }

   @Override
   public void resetPanelPositions() {
      dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.clear();
      super.resetPanelPositions();
      for (Panel panel : this.panels) {
         panel.restoreExpanded(true);
         panel.resetScroll();
      }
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
      return FloatingGuiBar.fit((int)(window.getGuiScaledWidth() / scale), (int)(window.getGuiScaledHeight() / scale));
   }

   @Override
   protected void reset() {
      super.reset();
      this.setFocused(null);
      if (this.searchBox != null) this.searchBox.setFocused(false);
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
   public void renderContents(GuiGraphics graphics, PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
      FloatingGuiBar l = this.bar();
      if (this.searchBox == null) return;
      FontRenderer font = FontRenderer.INSTANCE;
      Color accent = UIModule.INSTANCE.colorSetting.getValue();
      GuiDrawUtils.fillRect(poseStack, l.x(), l.searchY(), l.right(), l.searchY() + 22, new Color(26, 27, 34, 255));
      GuiDrawUtils.drawRectOutline(poseStack, l.x(), l.searchY(), l.right() - 1, l.searchY() + 21,
         this.searchBox.isFocused() ? ColorUtils.withAlpha(accent, 150) : BAR_EDGE);
      GuiDrawUtils.flush();
      String query = this.searchBox.getValue();
      float x = l.x() + 8;
      float y = l.searchY() + (22 - font.getHeight()) / 2.0F;
      float available = Math.max(1, l.width() - 32);
      ClickGuiSearchText.Selection selection = ClickGuiSearchText.selection(query.length(), this.searchBox.getCursorPosition(),
         ((EditBoxSelectionAccessor)this.searchBox).schizo$getSelectionAnchor());
      int start = 0;
      int caret = selection.caret();
      while (start < caret && font.getWidth(query.substring(start, caret)) > available - 5) start++;
      int end = query.length();
      while (end > start && font.getWidth(query.substring(start, end)) > available - 5) end--;
      if (query.isEmpty() && !this.searchBox.isFocused()) {
         String hint = "Search modules & settings  [Ctrl+F]";
         if (font.getWidth(hint) > available) hint = "Search  [Ctrl+F]";
         font.drawWithoutShadow(poseStack, hint, x, y, BAR_MUTED);
      } else {
         if (this.searchBox.isFocused() && selection.start() != selection.end()) {
            int left = Math.max(start, Math.min(end, selection.start()));
            int right = Math.max(start, Math.min(end, selection.end()));
            GuiDrawUtils.fillRect(poseStack, x + font.getWidth(query.substring(start, left)), y - 1,
               x + font.getWidth(query.substring(start, right)), y + font.getHeight() + 1, ColorUtils.withAlpha(accent, 100));
            GuiDrawUtils.flush();
         }
         String visibleQuery = query.substring(start, end);
         font.drawWithoutShadow(poseStack, visibleQuery, x, y, Color.WHITE);
         if (this.searchBox.isFocused() && end == query.length() && caret == query.length()
            && !this.searchCompletion.isEmpty()
            && font.getWidth(visibleQuery + this.searchCompletion) <= available) {
            font.drawWithoutShadow(poseStack, this.searchCompletion, x + font.getWidth(visibleQuery), y, BAR_MUTED);
         }
         if (this.searchBox.isFocused() && !this.getSearchCursor().isEmpty() && selection.start() == selection.end()) {
            float caretX = x + font.getWidth(query.substring(start, Math.min(end, caret)));
            GuiDrawUtils.fillRect(poseStack, caretX, y, caretX + 1, y + font.getHeight(), accent);
         }
      }
      if (!query.isEmpty()) {
         font.drawWithoutShadow(poseStack, "X", l.right() - 20, y, BAR_MUTED);
      }
      int hoveredTool = l.toolIndex(mouseX, mouseY);
      for (int i = 0; i < TOOL_LABELS.length; i++) {
         int tx = l.toolX(i);
         boolean hover = hoveredTool == i;
         GuiDrawUtils.fillRect(poseStack, tx, l.toolsY(), tx + l.toolWidth(), l.toolsY() + 21,
            hover ? ColorUtils.withAlpha(accent, 52) : new Color(33, 34, 42, 230));
         GuiDrawUtils.fillRect(poseStack, tx, l.toolsY() + 20, tx + l.toolWidth(), l.toolsY() + 21,
            hover ? accent : BAR_EDGE);
         GuiDrawUtils.flush();
         String label = font.getWidth(TOOL_LABELS[i]) + 6 <= l.toolWidth() ? TOOL_LABELS[i] : SHORT_TOOL_LABELS[i];
         if (font.getWidth(label) > l.toolWidth() - 2) label = label.substring(0, 1);
         font.drawWithoutShadow(poseStack, label, tx + (l.toolWidth() - font.getWidth(label)) / 2,
            l.toolsY() + (21 - font.getHeight()) / 2, Color.WHITE);
      }
      this.openModuleComponents.removeIf((java.util.function.Predicate<ModuleComponent>)component -> !component.isOpen());
   }

   @Override
   protected boolean usesExclusivePanelPointer() { return true; }

   @Override
   protected boolean isPanelPointerObscured(double x, double y) { return this.bar().contains(x, y); }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.closing) return false;
      if (this.hasPanelPointerCapture()) return true;
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      double x = event.x() / scale, y = event.y() / scale;
      FloatingGuiBar l = this.bar();
      if (l.contains(x, y)) {
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int tool = l.toolIndex(x, y);
            if (tool >= 0) {
               this.setEditingSetting(null);
               this.reset();
               switch (tool) {
                  case 0 -> this.openStudioChild(ClientContext.getHudEditor());
                  case 1 -> this.openStudioChild(new PerformanceCenterScreen());
                  case 2 -> ClientAccess.schizoMinecraft.setScreen(new ExpeditionScreen(this, 2));
                  case 3 -> ClientAccess.schizoMinecraft.setScreen(new HealthCenterScreen(this));
                  case 4 -> ClientAccess.schizoMinecraft.setScreen(new ThemeStudioScreen(this));
                  case 5 -> ClientAccess.schizoMinecraft.setScreen(new QuickAccessScreen(this));
               }
            } else if (l.searchHit(x, y)) {
               this.setEditingSetting(null);
               if (x >= l.right() - 28 && !this.searchBox.getValue().isEmpty()) this.clearSearch();
               else this.setInitialFocus(this.searchBox);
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
      if (this.hasPanelPointerCapture()) return true;
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      if (this.bar().contains(mouseX / scale, mouseY / scale)) return true;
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

   public double searchBarX() { return this.bar().x() + 10; }
   public double searchBarY() { return this.bar().searchY() + 10; }

   private void openStudioChild(ClientScreen child) {
      child.setParentScreen(this);
      ClientAccess.schizoMinecraft.setScreen(child);
   }

   @Override
   public void init() {
      super.resetPanelPositions();
      this.positionsInitialized = true;
      super.init();
      this.restoreFloatingPositions();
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

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.closing) {
         return true;
      }
      if (this.searchBox.isFocused()) {
         this.handleFocusedSearchKey(event);
         return true;
      }
      if (!this.searchBox.getValue().isEmpty() && event.key() == GLFW.GLFW_KEY_ESCAPE && this.editingSetting == null) {
         this.clearSearch();
         return true;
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
         if (!this.closing && this.editingSetting == null
            && event.key() == GLFW.GLFW_KEY_F && isControlDown()) {
            this.setInitialFocus(this.searchBox);
            return true;
         }
         this.handleSecretSequence(event.key());
         this.handlePresetPaste(event.key());
         return true;
      }
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      if (this.closing) {
         return true;
      }
      if (this.searchBox.isFocused()) {
         this.searchBox.charTyped(event);
         return true;
      }
      return super.charTyped(event);
   }

   public void addGamePanel() {
      GamePanel gamePanel = new GamePanel();
      this.panels.add(gamePanel);
      if (this.positionsInitialized) {
         int x = 10;
         for (Panel panel : this.panels) if (panel != gamePanel) x += panel.getWidth() + 3;
         gamePanel.setX(Math.min(x, (int)this.positionSpanX(gamePanel)));
         gamePanel.setY(5);
         this.restoreFloatingPosition(gamePanel);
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
      return Math.max(0, this.bar().searchY() - 3 - panel.getHeaderHeight());
   }

   private void restoreFloatingPosition(Panel panel) {
      var saved = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.get(floatingId(panel));
      if (saved != null) {
         panel.setX(saved.restoreX(this.positionSpanX(panel)));
         panel.setY(saved.restoreY(this.positionSpanY(panel)));
      }
      panel.restoreExpanded(!dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.isCollapsed(floatingId(panel)));
      panel.updateLayout();
   }

   private void restoreFloatingPositions() {
      var order = dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.order();
      this.panels.sort(java.util.Comparator.comparingInt(panel -> order.indexOf(floatingId(panel))));
      for (Panel panel : this.panels) this.restoreFloatingPosition(panel);
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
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
            dragged.setX(Math.clamp((int)(event.x() / scale) - dragged.dragOffsetX, 0, (int)this.positionSpanX(dragged)));
            dragged.setY(Math.clamp((int)(event.y() / scale) - dragged.dragOffsetY, 0, (int)this.positionSpanY(dragged)));
            dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.put(floatingId(dragged),
               dev.schizo.client.config.FloatingPanelPreferences.Position.capture(dragged.getX(), dragged.getY(),
                  this.positionSpanX(dragged), this.positionSpanY(dragged)));
            dragged.updateLayout();
            dev.schizo.client.config.FloatingPanelPreferences.GLOBAL.setOrder(this.panels.stream().map(ClickGuiScreen::floatingId).toList());
         }
      }
      return super.mouseReleased(event);
   }

   @Override
   public void closeWithTransition() {
      super.closeWithTransition();
      ClientContext.configurationManager.saveAsyncSnapshot();
   }

   public boolean isGamePanelUnlocked() {
      return this.gamePanelUnlocked;
   }

}
