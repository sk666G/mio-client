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
import dev.schizo.client.gui.components.HudModulePanel;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.GuiScaleUtils;
import dev.schizo.client.render.MaskShaderRenderer;
import dev.schizo.client.render.ClientRenderPipelines;
import dev.schizo.client.render.RenderTargetUtils;
import dev.schizo.client.utils.collections.IntPair;
import dev.schizo.client.utils.math.FloatBounds;
import dev.schizo.client.render.HudAnchorGroup;
import dev.schizo.client.render.HudHoverLabel;
import dev.schizo.client.utils.ClampedInterpolatedFloat;
import dev.schizo.client.render.RenderUtils;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiProjectionUtils;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.render.HudWidgetRenderer;
import dev.schizo.client.render.HudWidgetDrag;
import dev.schizo.client.render.HudWidgetSnap;
import dev.schizo.client.render.HudPeerSnap;
import dev.schizo.client.render.HudEditorGrid;
import dev.schizo.client.render.HudGroupAlignment;
import dev.schizo.client.render.HudGroupMove;
import dev.schizo.client.render.HudHorizontalAlignment;
import dev.schizo.client.render.HudVerticalAlignment;
import dev.schizo.client.utils.KeyUtils;
import dev.schizo.client.render.ResizableHudWidgetRenderer;
import dev.schizo.client.gui.components.StringSettingComponent;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.options.HudAnchor;
import dev.schizo.client.config.HudLayoutStore;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.Module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

public class HudEditorScreen extends ClientScreen implements ClientAccess {

   private final HUDModule hud;
   private final List<HudAnchorGroup> anchorGroups = new ArrayList<>();
   public static final HudHoverLabel hoverLabel = new HudHoverLabel();
   private final HudMarginController marginController = new HudMarginController();
   private final ClampedInterpolatedFloat hoverLabelOpacity = new ClampedInterpolatedFloat(
      () -> dev.schizo.client.modules.client.UIModule.INSTANCE == null ? 1F
         : dev.schizo.client.modules.client.UIModule.INSTANCE.getAnimationSpeed(), true, 150L
   );
   private final HudModulePanel modulePanel = new HudModulePanel();
   private HudWidgetRenderer draggedWidget;
   private PeerGuide peerGuideX,peerGuideY;
   private record PeerGuide(HudWidgetRenderer peer,HudPeerSnap.Match match,float viewport) {}
   private GroupDrag groupDrag;
   private boolean groupDragMoved;

   private record GroupDrag(List<HudWidgetRenderer> targets, List<HudGroupMove.Bounds> start,
                            double pointerX, double pointerY, int gridStep) {}
   private ResizableHudWidgetRenderer resizedWidget;
   private dev.schizo.client.render.HudWidgetResize.Gesture resizeGesture;
   private boolean centerPanelPending;
   private boolean directionsRefreshPending;
   private final List<HudWidgetRenderer> selection = new ArrayList<>();
   private boolean toolbarVisible = true;
   private HudToolbar.Action pressedToolbarAction, keyboardToolbarAction;
   private final StudioRowHover toolbarHover = new StudioRowHover();
   private int gridStep;
   private int dragGridStep;
   private double dragOffsetX;
   private double dragOffsetY;
   private double dragStartX, dragStartY;
   private boolean singleDragMoved;
   private float mouseX;
   private float mouseY;
   private static final int LAYOUT_HISTORY_CAPACITY = 100;
   private final HudLayoutHistory<LayoutSnapshot> layoutHistory =
      new HudLayoutHistory<>(LAYOUT_HISTORY_CAPACITY, HudEditorScreen::sameEditableLayout);

   private record WidgetLayoutState(
      HudWidgetRenderer widget,
      HudAnchor groupAnchor,
      float relativeX,
      float relativeY,
      HudHorizontalAlignment horizontalAlignment,
      HudVerticalAlignment verticalAlignment,
      float scale
   ) {
   }

   private record LayoutSnapshot(List<WidgetLayoutState> widgets) {
   }


   private LayoutSnapshot captureLayout() {
      List<WidgetLayoutState> widgetStates = new ArrayList<>();
      for (HudAnchorGroup group : this.getAnchorGroups()) {
         for (Object widgetElement : group.getWidgets()) {
            HudWidgetRenderer widget = (HudWidgetRenderer)widgetElement;
            float scale = widget instanceof ResizableHudWidgetRenderer resizable
               ? resizable.getSizeScale()
               : 1.0F;
            widgetStates.add(new WidgetLayoutState(
               widget,
               group.getAnchor(),
               widget.getRelativeX(),
               widget.getRelativeY(),
               widget.getHorizontalAlignment(),
               widget.getVerticalAlignment(),
               scale
            ));
         }
      }
      return new LayoutSnapshot(List.copyOf(widgetStates));
   }

   private void restoreLayout(LayoutSnapshot snapshot) {
      for (HudAnchorGroup group : this.getAnchorGroups()) {
         group.getWidgets().clear();
      }

      for (WidgetLayoutState state : snapshot.widgets()) {
         HudWidgetRenderer widget = state.widget();
         widget.setAnchor(state.groupAnchor());
         widget.setX(state.relativeX(), false);
         widget.setY(state.relativeY(), false);
         widget.setHorizontalAlignment(state.horizontalAlignment());
         widget.setVerticalAlignment(state.verticalAlignment());
         if (widget instanceof ResizableHudWidgetRenderer resizable) {
            resizable.setSizeScale(state.scale());
         }

         HudAnchorGroup group = this.getAnchorGroup(state.groupAnchor());
         if (group != null) {
            group.getWidgets().add(widget);
         }
         widget.updateDirections();
      }

      this.requestDirectionRefresh();
   }

   /** Exports only widget placement and scale; module settings remain in the normal client config. */
   public JsonObject exportLayoutPreset() {
      // Export committed geometry rather than ending history while a pointer
      // still owns a mutable drag or resize.
      this.cancelPendingLayoutGesture();
      LayoutSnapshot snapshot = this.captureLayout();
      JsonObject layout = new JsonObject();
      layout.addProperty("version", HudLayoutStore.CURRENT_SCHEMA_VERSION);
      JsonArray widgets = new JsonArray();

      for (WidgetLayoutState state : snapshot.widgets()) {
         JsonObject widget = new JsonObject();
         widget.addProperty("module", state.widget().getWidgetModule().getConfigName());
         widget.addProperty("anchor", state.groupAnchor().name());
         widget.addProperty("x", state.relativeX());
         widget.addProperty("y", state.relativeY());
         widget.addProperty("horizontal", state.horizontalAlignment().name());
         widget.addProperty("vertical", state.verticalAlignment().name());
         widget.addProperty("scale", state.scale());
         widgets.add(widget);
      }

      layout.add("widgets", widgets);
      return layout;
   }

   /** Validates a saved layout completely before changing the live widget groups. */
   public void applyLayoutPreset(JsonObject layout) {
      this.applyLayoutPreset(layout, true);
   }

   private void applyLayoutPreset(JsonObject layout, boolean recordHistory) {
      if (layout == null || !layout.has("version") || !layout.get("version").isJsonPrimitive()
         || !layout.get("version").getAsJsonPrimitive().isNumber()
         || layout.get("version").getAsDouble() != HudLayoutStore.CURRENT_SCHEMA_VERSION
         || !layout.has("widgets") || !layout.get("widgets").isJsonArray()) {
         throw new IllegalArgumentException("Unsupported or malformed HUD layout");
      }

      Map<String, HudWidgetModule> modulesByName = new HashMap<>();
      for (Object moduleElement : ClientContext.moduleRegistry.getRegistry()) {
         Module module = (Module)moduleElement;
         if (module instanceof HudWidgetModule widgetModule) {
            modulesByName.putIfAbsent(widgetModule.getConfigName(), widgetModule);
         }
      }

      JsonArray widgetArray = layout.getAsJsonArray("widgets");
      if (widgetArray.size() > 512) {
         throw new IllegalArgumentException("HUD layout contains too many widgets");
      }

      List<WidgetLayoutState> restoredStates = new ArrayList<>(widgetArray.size());
      Set<String> restoredNames = new HashSet<>();
      for (JsonElement element : widgetArray) {
         if (!element.isJsonObject()) {
            throw new IllegalArgumentException("HUD layout contains an invalid widget entry");
         }
         JsonObject widgetJson = element.getAsJsonObject();
         String moduleName = readRequiredString(widgetJson, "module");
         if (!restoredNames.add(moduleName)) {
            throw new IllegalArgumentException("HUD layout contains a duplicate widget: " + moduleName);
         }
         HudWidgetModule widgetModule = modulesByName.get(moduleName);
         if (widgetModule == null || widgetModule.getRenderer() == null) {
            // A layout created by a newer client can contain widgets this client does not know.
            continue;
         }

         HudAnchor anchor = readEnum(widgetJson, "anchor", HudAnchor.class);
         HudHorizontalAlignment horizontal = readEnum(
            widgetJson, "horizontal", HudHorizontalAlignment.class
         );
         HudVerticalAlignment vertical = readEnum(widgetJson, "vertical", HudVerticalAlignment.class);
         float relativeX = readNormalizedCoordinate(widgetJson, "x");
         float relativeY = readNormalizedCoordinate(widgetJson, "y");
         float scale = readFloat(widgetJson, "scale");
         if (scale < 0.5F || scale > 2.0F) {
            throw new IllegalArgumentException("HUD widget scale is outside the supported range");
         }

         restoredStates.add(new WidgetLayoutState(
            widgetModule.getRenderer(), anchor, relativeX, relativeY, horizontal, vertical, scale
         ));
      }

      // The replacement has been prepared. Retire any previous gesture before
      // capturing its rollback baseline or recording a new history entry.
      this.cancelPendingLayoutGesture();
      // Retain widgets introduced after a layout was saved instead of silently removing them.
      LayoutSnapshot current = this.captureLayout();
      for (WidgetLayoutState currentState : current.widgets()) {
         String moduleName = currentState.widget().getWidgetModule().getConfigName();
         if (restoredNames.add(moduleName)) {
            restoredStates.add(currentState);
         }
      }

      if (recordHistory) this.beginLayoutEdit();
      try {
         this.restoreLayout(new LayoutSnapshot(List.copyOf(restoredStates)));
      } catch (RuntimeException failure) {
         try { this.restoreLayout(current); }
         catch (RuntimeException rollback) { if (failure != rollback) failure.addSuppressed(rollback); }
         if (recordHistory) this.layoutHistory.cancelEdit();
         throw failure;
      }
      if (recordHistory) this.finishLayoutEdit();
   }

   public LayoutPreview beginLayoutPreview(JsonObject layout) {
      this.cancelPendingLayoutGesture();
      LayoutSnapshot before = this.captureLayout();
      this.applyLayoutPreset(layout, false);
      return new LayoutPreview(new HudLayoutPreview<>(before, this.captureLayout(), this.layoutHistory, HudEditorScreen::sameEditableLayout));
   }

   private static boolean sameEditableLayout(LayoutSnapshot first, LayoutSnapshot second) {
      if (first.widgets().size() != second.widgets().size()) return false;
      for (int index = 0; index < first.widgets().size(); index++) {
         WidgetLayoutState a = first.widgets().get(index), b = second.widgets().get(index);
         if (a.widget() != b.widget() || a.groupAnchor() != b.groupAnchor()
            || a.horizontalAlignment() != b.horizontalAlignment() || a.verticalAlignment() != b.verticalAlignment()
            || Float.compare(a.scale(), b.scale()) != 0) return false;
         // Anchors/alignment recompute these coordinates during rendering as widget sizes change.
         if (a.groupAnchor() == HudAnchor.NONE) {
            if (a.horizontalAlignment() == HudHorizontalAlignment.FREE && Float.compare(a.relativeX(), b.relativeX()) != 0) return false;
            if (a.verticalAlignment() == HudVerticalAlignment.FREE && Float.compare(a.relativeY(), b.relativeY()) != 0) return false;
         }
      }
      return true;
   }

   public final class LayoutPreview {
      private final HudLayoutPreview<LayoutSnapshot> preview;
      private LayoutPreview(HudLayoutPreview<LayoutSnapshot> preview) { this.preview = preview; }
      public boolean commit() { return this.preview.commit(captureLayout()); }
      public void cancel() {
         LayoutSnapshot previous = this.preview.cancel(captureLayout());
         if (previous != null) restoreLayout(previous);
      }
   }

   private static String readRequiredString(JsonObject object, String key) {
      JsonElement value = object.get(key);
      if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
         throw new IllegalArgumentException("HUD layout is missing a valid " + key + " value");
      }
      String text = value.getAsString();
      if (text.isBlank() || text.length() > 128) {
         throw new IllegalArgumentException("HUD layout contains an invalid " + key + " value");
      }
      return text;
   }

   private static float readNormalizedCoordinate(JsonObject object, String key) {
      float value = readFloat(object, key);
      if (value < 0.0F || value > 1.0F) {
         throw new IllegalArgumentException("HUD layout coordinate is outside the supported range");
      }
      return value;
   }

   private static float readFloat(JsonObject object, String key) {
      JsonElement value = object.get(key);
      if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
         throw new IllegalArgumentException("HUD layout is missing a valid " + key + " value");
      }
      float number = value.getAsFloat();
      if (!Float.isFinite(number)) {
         throw new IllegalArgumentException("HUD layout contains a non-finite " + key + " value");
      }
      return number;
   }

   private static <T extends Enum<T>> T readEnum(JsonObject object, String key, Class<T> enumType) {
      String value = readRequiredString(object, key);
      try {
         return Enum.valueOf(enumType, value);
      } catch (IllegalArgumentException invalidValue) {
         throw new IllegalArgumentException("HUD layout contains an invalid " + key + " value", invalidValue);
      }
   }

   /** Starts a layout gesture. Multiple calls during the same gesture share one snapshot. */
   public void beginLayoutEdit() {
      if (!this.layoutHistory.hasPendingEdit()) {
         this.layoutHistory.beginEdit(this.captureLayout());
      }
   }

   /** Commits one layout gesture, recording it only if something actually changed. */
   public void finishLayoutEdit() {
      if (this.layoutHistory.hasPendingEdit()) {
         this.layoutHistory.finishEdit(this.captureLayout());
      }
   }

   /** Cancels the in-progress gesture and restores its starting layout. */
   public void cancelLayoutEdit() {
      this.layoutHistory.cancelEdit(this::restoreLayout);
   }

   private boolean cancelPendingLayoutGesture() {
      peerGuideX=peerGuideY=null;
      boolean hadGesture = this.layoutHistory.hasPendingEdit() || this.draggedWidget != null
         || this.resizedWidget != null || this.groupDrag != null || this.marginController.active();

      this.marginController.cancel();
      if (this.draggedWidget != null) {
         this.draggedWidget.setSelected(false);
         this.draggedWidget = null;
      }

      this.singleDragMoved = false;
      this.resizedWidget = null;
      this.resizeGesture = null;
      this.groupDrag = null;
      this.groupDragMoved = false;
      this.cancelLayoutEdit();
      return hadGesture;
   }

   private void undoLayoutEdit() {
      if (this.cancelPendingLayoutGesture()) {
         return;
      }
      if (!this.layoutHistory.canUndo()) {
         return;
      }
      this.layoutHistory.undo(this.captureLayout(), this::restoreLayout);
   }

   private void redoLayoutEdit() {
      if (this.cancelPendingLayoutGesture()) {
         return;
      }
      if (!this.layoutHistory.canRedo()) {
         return;
      }
      this.layoutHistory.redo(this.captureLayout(), this::restoreLayout);
   }

   public boolean isResizing(ResizableHudWidgetRenderer widget) {
      return this.resizedWidget == widget;
   }

   private boolean pointerOverPanel(double x, double y) {
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      for (Panel panel : this.panels) {
         if (panel.isMouseOver(x / scale, y / scale)) {
            return true;
         }
      }
      return false;
   }

   private IntPair getArrowKeyOffset(int keyCode) {
      int step = KeyUtils.isShiftDown() ? 10 : 1;
      return switch (keyCode) {
         case 262 -> new IntPair(step, 0);
         case 263 -> new IntPair(-step, 0);
         case 264 -> new IntPair(0, step);
         case 265 -> new IntPair(0, -step);
         default -> null;
      };
   }

   public HudEditorScreen() {
      this.hud = java.util.Objects.requireNonNull(
         ClientContext.getModule(HUDModule.class),
         "HUD module must be registered before creating the HUD editor"
      );
      this.panels
         .add(this.modulePanel);

      for (HudAnchor anchor : HudAnchor.values()) {
         this.anchorGroups.add(new HudAnchorGroup(anchor));
      }
   }

   private void applyDragSnapping(HudWidgetRenderer widget, float[] size, float screenWidth, float screenHeight) {
      if (this.dragGridStep > 0) {
         peerGuideX=peerGuideY=null;
         widget.setX(HudEditorGrid.snap(widget.getX(), screenWidth, size[0], this.dragGridStep), true);
         widget.setY(HudEditorGrid.snap(widget.getY(), screenHeight, size[1], this.dragGridStep), true);
         return;
      }
      peerGuideX=peerGuideY=null;
      float x=widget.getX(),y=widget.getY();
      var screenX=HudWidgetSnap.resolve(x,size[0],screenWidth,hud.getSafeX(),5F);
      var screenY=HudWidgetSnap.resolve(y,size[1],screenHeight,hud.getSafeY(),5F);
      float snappedX=HudWidgetSnap.position(screenX,size[0],screenWidth,hud.getSafeX());
      float snappedY=HudWidgetSnap.position(screenY,size[1],screenHeight,hud.getSafeY());
      boolean screenFitX=Float.isFinite(snappedX)&&snappedX>=0&&(double)snappedX+size[0]<=screenWidth;
      boolean screenFitY=Float.isFinite(snappedY)&&snappedY>=0&&(double)snappedY+size[1]<=screenHeight;
      if(!screenFitX) peerGuideX=nearestPeer(widget,x,size[0],screenWidth,true);
      if(!screenFitY) peerGuideY=nearestPeer(widget,y,size[1],screenHeight,false);
      widget.setX(screenFitX?snappedX:peerGuideX==null?x:peerGuideX.match().position(),true);
      widget.setY(screenFitY?snappedY:peerGuideY==null?y:peerGuideY.match().position(),true);
   }

   private PeerGuide nearestPeer(HudWidgetRenderer widget,float position,float extent,float viewport,boolean horizontal) {
      return nearestPeer(List.of(widget),position,extent,viewport,horizontal);
   }

   private PeerGuide nearestPeer(List<HudWidgetRenderer> excluded,float position,float extent,float viewport,boolean horizontal) {
      PeerGuide best=null;
      for(HudAnchorGroup group:anchorGroups) {
         for(Object item:group.getWidgets()) {
            HudWidgetRenderer peer=(HudWidgetRenderer)item;
            if(excluded.contains(peer)||!peer.isEnabled()) continue;
            float[] size=peer.getDimensions();
            var match=HudPeerSnap.nearest(position,extent,viewport,horizontal?peer.getX():peer.getY(),size[horizontal?0:1],5F);
            if(match!=null && (best==null || HudPeerSnap.better(best.match(),match)==match))
               best=new PeerGuide(peer,match,viewport);
         }
      }
      return best;
   }

   private boolean renderPeerGuide(PoseStack poses,HudWidgetRenderer widget,PeerGuide guide,float viewport,boolean horizontal) {
      int axis=horizontal?0:1;
      return renderPeerGuide(poses,horizontal?widget.getX():widget.getY(),widget.getDimensions()[axis],guide,viewport,horizontal);
   }

   private boolean renderPeerGuide(PoseStack poses,float position,float extent,PeerGuide guide,float viewport,boolean horizontal) {
      if(guide==null||viewport!=guide.viewport()||!guide.peer().isEnabled()) return false;
      var group=getAnchorGroup(guide.peer().getAnchor());
      if(group==null||!group.getWidgets().contains(guide.peer())) return false;
      int axis=horizontal?0:1;
      if(!HudPeerSnap.aligned(guide.match(),position,extent,
         horizontal?guide.peer().getX():guide.peer().getY(),guide.peer().getDimensions()[axis])) return false;
      renderSnapGuide(poses,guide.match().line(),horizontal);
      return true;
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
      if (this.marginController.active()) {
         this.marginController.mouseDragged(event.x(), event.y(), event.button());
         return true;
      }
      if (this.pressedToolbarAction != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
      if (this.groupDrag != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         this.updateGroupDrag(event.x(), event.y());
         return true;
      }
      if (this.resizedWidget != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         if (this.resizedWidget.isEnabled()) {
            this.resizedWidget.resizeFrom(this.resizeGesture, event.x(), event.y());
         } else {
            this.cancelPendingLayoutGesture();
         }
         return true;
      }
      if (this.draggedWidget != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         if (!this.draggedWidget.isEnabled()) {
            this.cancelPendingLayoutGesture();
            return true;
         }
         this.updateSingleDrag(event.x(), event.y());
         return true;
      }
      return super.mouseDragged(event, dragX, dragY);
   }

   private boolean updateSingleDrag(double x, double y) {
      if (!Double.isFinite(x) || !Double.isFinite(y)) return false;
      if (!this.singleDragMoved && !HudWidgetDrag.hasMoved(this.dragStartX, this.dragStartY, x, y)) return true;
      HudWidgetRenderer widget = this.draggedWidget;
      if (!this.singleDragMoved) {
         this.singleDragMoved = true;
         this.getAnchorGroup(widget.getAnchor()).getWidgets().remove(widget);
         this.appendWidget(HudAnchor.NONE, widget);
         widget.setAnchor(HudAnchor.NONE);
         widget.resetSnapping();
      }
      float[] size = widget.getDimensions();
      float screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
      float screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
      widget.setX(HudWidgetDrag.clampCoordinate(x, this.dragOffsetX, screenWidth, size[0]), true);
      widget.setY(HudWidgetDrag.clampCoordinate(y, this.dragOffsetY, screenHeight, size[1]), true);
      this.applyDragSnapping(widget, size, screenWidth, screenHeight);
      widget.updateDirections();
      return true;
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      if (this.marginController.active()) {
         this.marginController.mouseReleased(event.x(), event.y(), event.button());
         return true;
      }
      if (this.pressedToolbarAction != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         HudToolbar.Action pressed = this.pressedToolbarAction;
         this.pressedToolbarAction = null;
         if (!this.closing && this.toolbarLayout().hit(event.x(), event.y()) == pressed && this.toolbarEnabled(pressed)) {
            this.runToolbarAction(pressed);
         }
         return true;
      }
      if (this.groupDrag != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         this.updateGroupDrag(event.x(), event.y());
         if (this.groupDrag != null) {
            if (this.groupDragMoved) {
               this.groupDrag = null;
               peerGuideX=peerGuideY=null;
               this.groupDragMoved = false;
               this.finishLayoutEdit();
            } else this.cancelPendingLayoutGesture();
         }
         return true;
      }
      if (this.resizedWidget != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         if (this.resizedWidget.isEnabled()) {
            this.resizedWidget.resizeFrom(this.resizeGesture, event.x(), event.y());
            this.resizedWidget = null;
            this.resizeGesture = null;
            this.finishLayoutEdit();
         } else {
            this.cancelPendingLayoutGesture();
         }
         return true;
      }
      boolean released = super.mouseReleased(event);
      if (this.draggedWidget != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         if (!this.draggedWidget.isEnabled()) {
            this.cancelPendingLayoutGesture();
            return true;
         }
         if (!HudWidgetDrag.hasMoved(this.dragStartX, this.dragStartY, event.x(), event.y())
            || !this.updateSingleDrag(event.x(), event.y()) || !this.singleDragMoved) {
            this.cancelPendingLayoutGesture();
            return true;
         }
         HudWidgetRenderer widget = this.draggedWidget;
         int screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
         int screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
         HudAnchorGroup freeGroup = this.getAnchorGroup(HudAnchor.NONE);
         HudAnchorGroup destination = freeGroup;
         if (this.dragGridStep == 0) {
            widget.updateSnapping(screenWidth, screenHeight, 5.0F);
            destination = this.findDropGroup(widget);
         } else {
            widget.resetSnapping();
         }
         if (destination != freeGroup) {
            destination.getWidgets().addLast(widget);
            freeGroup.getWidgets().remove(widget);
         }
         widget.setAnchor(destination.getAnchor());
         widget.setSelected(false);
         this.draggedWidget = null;
         this.singleDragMoved = false;
         peerGuideX=peerGuideY=null;
         this.finishLayoutEdit();
         return true;
      }

      return released;
   }

   private HudAnchorGroup findDropGroup(HudWidgetRenderer dragged) {
      FloatBounds bounds = dragged.getBounds();
      for (HudAnchorGroup group : this.anchorGroups) {
         for (Object entry : group.getWidgets()) {
            HudWidgetRenderer other = (HudWidgetRenderer)entry;
            if (other != dragged && other.getBounds().intersects(bounds)) {
               return group;
            }
         }
      }

      FloatBounds snapBounds = bounds.expand(5.0F);
      for (HudAnchor anchor : HudAnchor.values()) {
         if (anchor.getBounds().intersects(snapBounds)) {
            return this.getAnchorGroup(anchor);
         }
      }
      return this.getAnchorGroup(HudAnchor.NONE);
   }

   private ModuleComponent findModuleRow(HudWidgetRenderer widget) {
      for (Object child : this.modulePanel.getChildren()) {
         if (child instanceof ModuleComponent row && row.getModule() == widget.getWidgetModule()) {
            return row;
         }
      }
      return null;
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (this.marginController.active() || this.toolbarLayout().contains(mouseX, mouseY)) return true;
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.marginController.active()) return true;
      if (this.closing || this.layoutHistory.hasPendingEdit() || this.draggedWidget != null || this.resizedWidget != null || this.groupDrag != null) {
         return true;
      }
      this.keyboardToolbarAction = null;
      HudToolbar.Layout toolbar = this.toolbarLayout();
      if (toolbar.contains(event.x(), event.y())) {
         if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            this.pruneSelection();
            this.pressedToolbarAction = toolbar.hit(event.x(), event.y());
            if (this.pressedToolbarAction == null) this.pressedToolbarAction = HudToolbar.Action.BACKGROUND;
         }
         return true;
      }
      if (this.pointerOverPanel(event.x(), event.y())) {
         return super.mouseClicked(event, doubleClick);
      }
      HudWidgetRenderer widget = this.findHoveredWidget(event.x(), event.y());
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && KeyUtils.isControlDown()) {
         if (widget == null) this.selection.clear();
         else if (!this.selection.remove(widget)) this.selection.add(widget);
         return true;
      }
      this.pruneSelection();
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && this.selection.size() >= 2
         && this.selection.contains(widget)
         && !(widget instanceof ResizableHudWidgetRenderer resizable && resizable.isResizeHandleHovered(event.x(), event.y()))) {
         this.startGroupDrag(event.x(), event.y());
         return true;
      }
      if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
         this.selection.clear();
         if (widget != null) this.selection.add(widget);
      }
      if (widget != null && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
         if (widget instanceof ResizableHudWidgetRenderer resizable && resizable.isResizeHandleHovered(event.x(), event.y())) {
            this.beginLayoutEdit();
            if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
               resizable.setSizeScale(1.0F);
               this.finishLayoutEdit();
            } else {
               var gesture = resizable.beginResize(event.x(), event.y());
               if (gesture.valid()) {
                  this.resizedWidget = resizable;
                  this.resizeGesture = gesture;
               } else this.cancelPendingLayoutGesture();
            }
         } else if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            this.beginLayoutEdit();
            this.dragGridStep = this.gridStep;
            this.dragStartX = event.x();
            this.dragStartY = event.y();
            this.singleDragMoved = false;
            this.dragOffsetX = event.x() - widget.getX();
            this.dragOffsetY = event.y() - widget.getY();
            widget.setSelected(true);
            peerGuideX=peerGuideY=null;
            this.draggedWidget = widget;
         } else {
            ModuleComponent row = this.findModuleRow(widget);
            if (row != null) {
               row.toggleOpen();
            }
         }
         return true;
      }
      if (this.marginController.mouseClicked(event.x(), event.y(), event.button())) return true;

      return super.mouseClicked(event, doubleClick);
   }

   private void snapWidgetAxis(
      PoseStack poseStack, HudWidgetRenderer widget, float widgetSize, float screenSize, float margin, boolean horizontal
   ) {
      this.renderScreenSnapAxis(poseStack, horizontal ? widget.getX() : widget.getY(),
         widgetSize, screenSize, margin, horizontal);
   }

   private void renderScreenSnapAxis(PoseStack poseStack, float position, float widgetSize,
                                     float screenSize, float margin, boolean horizontal) {
      HudWidgetSnap.Target target = HudWidgetSnap.alignedTarget(position, widgetSize, screenSize, margin);
      if (target == HudWidgetSnap.Target.NONE) {
         return;
      }

      float snappedPosition = HudWidgetSnap.position(target, widgetSize, screenSize, margin);
      if(!Float.isFinite(snappedPosition)||Math.abs(position-snappedPosition)>0.01F) return;
      switch (target) {
         case CENTER -> {
            this.renderSnapGuide(poseStack, screenSize / 2F - 0.25F, horizontal);
         }
         case LEADING -> this.renderSnapGuide(poseStack, snappedPosition - 0.5F, horizontal);
         case TRAILING -> this.renderSnapGuide(poseStack, snappedPosition + widgetSize, horizontal);
         case NONE -> {
         }
      }

      // Guides are visual only. Drag input owns position changes.
   }

   private void snapWidget(
      GuiGraphics graphics, PoseStack poseStack, HudWidgetRenderer widget, float[] size
   ) {
      float screenWidth = graphics.guiWidth();
      float screenHeight = graphics.guiHeight();
      if(!renderPeerGuide(poseStack,widget,peerGuideX,screenWidth,true))
         this.snapWidgetAxis(poseStack,widget,size[0],screenWidth,hud.getSafeX(),true);
      if(!renderPeerGuide(poseStack,widget,peerGuideY,screenHeight,false))
         this.snapWidgetAxis(poseStack,widget,size[1],screenHeight,hud.getSafeY(),false);
   }

   private void renderSnapGuide(PoseStack poseStack, double position, boolean vertical) {
      int screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
      int screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
      float coordinate = HudWidgetSnap.guideStart((float)position, vertical ? screenWidth : screenHeight, 0.5F);
      if (!Float.isFinite(coordinate) || screenWidth <= 0 || screenHeight <= 0) return;
      Color guideColor = ColorUtils.withAlpha(ColorUtils.getThemeColor(), 190);
      if (vertical) {
         GuiDrawUtils.fillRect(
            poseStack,
            coordinate,
            0.0F,
            coordinate
               + 0.5F,
            screenHeight,
            guideColor
         );
      } else {
         GuiDrawUtils.fillRect(
            poseStack,
            0.0F,
            coordinate,
            screenWidth,
            coordinate
               + 0.5F,
            guideColor
         );
      }
   }

   private void swapAnchorContents(HudAnchor firstAnchor, HudAnchor secondAnchor) {
      HudAnchorGroup firstGroup = this.getAnchorGroup(firstAnchor);
      HudAnchorGroup secondGroup = this.getAnchorGroup(secondAnchor);
      ArrayList firstWidgets = new ArrayList(
         firstGroup.getWidgets()
      );
      firstGroup.getWidgets()
         .clear();

      for (Object secondWidgetElement : secondGroup.getWidgets()) {
         HudWidgetRenderer secondWidget = (HudWidgetRenderer)secondWidgetElement;
         firstGroup.getWidgets()
            .add(secondWidget);
      }

      secondGroup.getWidgets()
         .clear();

      for (Object firstWidgetElement : firstWidgets) {
         HudWidgetRenderer firstWidget = (HudWidgetRenderer)firstWidgetElement;
         secondGroup.getWidgets().add(firstWidget);
      }

      for (Object widgetElement : firstGroup.getWidgets()) {
         ((HudWidgetRenderer)widgetElement).setAnchor(firstAnchor);
      }
      for (Object widgetElement : secondGroup.getWidgets()) {
         ((HudWidgetRenderer)widgetElement).setAnchor(secondAnchor);
      }
   }

   public void addWidget(HudAnchor anchor, HudWidgetRenderer widget) {
      java.util.Objects.requireNonNull(this.getAnchorGroup(anchor), "anchor");
      java.util.Objects.requireNonNull(widget, "widget");
      this.cancelPendingLayoutGesture();
      // Registration or external re-anchoring changes the scope of full snapshots.
      this.layoutHistory.clear();
      this.appendWidget(anchor, widget);
   }

   private void appendWidget(HudAnchor anchor, HudWidgetRenderer widget) {
      this.getAnchorGroup(anchor).getWidgets().add(widget);
   }

   public void addWidget(HudWidgetRenderer widget) {
      this.addWidget(HudAnchor.NONE, widget);
   }

   public HudAnchorGroup getAnchorGroup(HudAnchor anchor) {
      for (HudAnchorGroup group : this.getAnchorGroups()) {
         if (group.getAnchor()
            == anchor) {
            return group;
         }
      }

      return null;
   }

   public void renderWidgets(
      PoseStack poseStack, double mouseX, double mouseY
   ) {
      if (!hud.bloomSetting.getValue()) {
         this.renderWidgetContents(poseStack, mouseX, mouseY);
         return;
      }

      GuiDrawUtils.flush();
      MaskShaderRenderer.setParameters(
         hud.bloomRadiusSetting.getValue(), hud.bloomStrengthSetting.getValue(), 1.0F, 1.0F
      );
      RenderTarget mainTarget = ClientAccess.schizoMinecraft.getMainRenderTarget();
      try {
         MaskShaderRenderer.captureMask(() -> {
            this.renderWidgetContents(poseStack, mouseX, mouseY);
            GuiDrawUtils.flush();
         }, Color.black);
         MaskShaderRenderer.renderEffect("glowy");
         RenderUtils.blitToMain(MaskShaderRenderer.maskTarget(), ClientRenderPipelines.BLIT_PREMULTIPLIED_ALPHA);
      } finally {
         RenderTargetUtils.setMainRenderTarget(mainTarget);
      }
   }

   private void renderWidgetContents(
      PoseStack poseStack, double mouseX, double mouseY
   ) {
      for (HudAnchorGroup group : this.getAnchorGroups()) {
         group.render(poseStack, mouseX, mouseY);
      }

      if (this.directionsRefreshPending) {
         for (HudAnchorGroup groupToRefresh : this.anchorGroups) {
            for (Object widgetElement : groupToRefresh.getWidgets()) {
               HudWidgetRenderer widget = (HudWidgetRenderer)widgetElement;
               widget.updateDirections();
            }
         }

         this.directionsRefreshPending = false;
      }
   }

   public void removeWidget(HudWidgetRenderer widget) {
      this.selection.remove(widget);
      // A pending snapshot contains every widget, not just the gesture targets.
      // Retire it before removal so later cancellation cannot reinsert this widget.
      this.cancelPendingLayoutGesture();
      for (HudAnchorGroup group : this.getAnchorGroups()) {
         if (group.getWidgets()
            .remove(widget)) {
            // Older snapshots must not reinsert a removed renderer.
            this.layoutHistory.clear();
            return;
         }
      }
   }

   @Override
   protected void init() {
      this.pressedToolbarAction = null;
      this.keyboardToolbarAction = null;
      this.toolbarHover.clear();
      this.selection.clear();
      this.cancelPendingLayoutGesture();
      super.init();
      this.centerPanelPending = true;
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (this.marginController.active()) {
         if (event.key() == GLFW.GLFW_KEY_ESCAPE) this.cancelPendingLayoutGesture();
         return true;
      }
      if (this.pressedToolbarAction != null) {
         if (event.key() == GLFW.GLFW_KEY_ESCAPE) this.pressedToolbarAction = HudToolbar.Action.BACKGROUND;
         return true;
      }
      if (event.key() == GLFW.GLFW_KEY_ESCAPE
         && (this.layoutHistory.hasPendingEdit() || this.draggedWidget != null || this.resizedWidget != null || this.groupDrag != null)) {
         this.cancelPendingLayoutGesture();
         return true;
      }
      if (this.focusedSetting() != null) {
         this.keyboardToolbarAction = null;
         return super.keyPressed(event);
      }
      if (this.handleToolbarKeyboard(event)) return true;
      if (event.key() == GLFW.GLFW_KEY_T && !KeyUtils.isControlDown() && !KeyUtils.isShiftDown()
         && !this.layoutHistory.hasPendingEdit() && this.pressedToolbarAction == null) {
         this.toolbarVisible = !this.toolbarVisible;
         this.keyboardToolbarAction = null;
         return true;
      }
      if (!this.pointerOverPanel(this.mouseX, this.mouseY)) {
         if (KeyUtils.isControlDown() && event.key() == GLFW.GLFW_KEY_Z) {
            if (KeyUtils.isShiftDown()) {
               this.redoLayoutEdit();
            } else {
               this.undoLayoutEdit();
            }
            return true;
         }
         if (KeyUtils.isControlDown() && event.key() == GLFW.GLFW_KEY_Y) {
            this.redoLayoutEdit();
            return true;
         }

         if (this.draggedWidget != null || this.resizedWidget != null || this.groupDrag != null) {
            return super.keyPressed(event);
         }
         if (event.key() == GLFW.GLFW_KEY_G && !KeyUtils.isControlDown() && !KeyUtils.isShiftDown()) {
            this.gridStep = HudEditorGrid.next(this.gridStep);
            return true;
         }
         HudWidgetRenderer widget = this.findHoveredWidget(this.mouseX, this.mouseY);
         IntPair offset = this.getArrowKeyOffset(event.key());
         this.pruneSelection();
         if (KeyUtils.isControlDown() && KeyUtils.isShiftDown()) {
            HudGroupAlignment.Mode mode = switch (event.key()) {
               case GLFW.GLFW_KEY_LEFT -> HudGroupAlignment.Mode.LEFT;
               case GLFW.GLFW_KEY_RIGHT -> HudGroupAlignment.Mode.RIGHT;
               case GLFW.GLFW_KEY_UP -> HudGroupAlignment.Mode.TOP;
               case GLFW.GLFW_KEY_DOWN -> HudGroupAlignment.Mode.BOTTOM;
               case GLFW.GLFW_KEY_H -> HudGroupAlignment.Mode.CENTER_X;
               case GLFW.GLFW_KEY_V -> HudGroupAlignment.Mode.CENTER_Y;
               case GLFW.GLFW_KEY_X -> HudGroupAlignment.Mode.DISTRIBUTE_X;
               case GLFW.GLFW_KEY_D -> HudGroupAlignment.Mode.DISTRIBUTE_Y;
               default -> null;
            };
            if (mode != null) {
               if (this.selection.size() >= 2) this.alignSelection(mode);
               return true;
            }
         }
         if (offset != null && (!this.selection.isEmpty() || widget != null && widget.isEnabled())) {
            List<HudWidgetRenderer> targets = this.selection.isEmpty() ? List.of(widget) : List.copyOf(this.selection);
            this.moveSelection(targets, offset.first(), offset.second());
            return true;
         } else {
            switch (event.key()) {
               case 73:
                  if (!(ClientContext.getClickGui().getEditingSetting() instanceof StringSettingComponent)) {
                     this.beginLayoutEdit();
                     this.swapAnchorContents(HudAnchor.BOTTOM_LEFT, HudAnchor.BOTTOM_RIGHT);
                     this.swapAnchorContents(HudAnchor.TOP_LEFT, HudAnchor.TOP_RIGHT);
                     this.requestDirectionRefresh();
                     this.finishLayoutEdit();
                  }
                  break;
               case 259:
               case 261:
                  if (widget != null && widget.isEnabled()) {
                     widget.getWidgetModule().setToggled(false);
                  }
            }
         }
      }

      return super.keyPressed(event);
   }

   private void pruneSelection() {
      this.selection.removeIf(widget -> !widget.isEnabled() || this.anchorGroups.stream()
         .noneMatch(group -> group.getWidgets().contains(widget)));
   }

   private void alignSelection(HudGroupAlignment.Mode mode) {
      var window = ClientAccess.schizoMinecraft.getWindow();
      List<HudWidgetRenderer> targets = List.copyOf(this.selection);
      List<HudGroupMove.Bounds> bounds = new ArrayList<>();
      for (HudWidgetRenderer widget : targets) {
         float[] size = widget.getDimensions();
         bounds.add(new HudGroupMove.Bounds(widget.getX(), widget.getY(), size[0], size[1]));
      }
      var positions = HudGroupAlignment.plan(bounds, window.getGuiScaledWidth(), window.getGuiScaledHeight(), mode);
      if (positions.isEmpty()) return;
      boolean changed = false;
      for (int i = 0; i < targets.size(); i++) {
         var old = bounds.get(i);
         var next = positions.get(i);
         if (Math.abs(next.x() - old.x()) > 0.001F || Math.abs(next.y() - old.y()) > 0.001F) changed = true;
      }
      if (!changed) return;
      this.beginLayoutEdit();
      for (int i = 0; i < targets.size(); i++) {
         var next = positions.get(i);
         // Even an unchanged anchored member can shift when another member leaves its stack.
         HudWidgetRenderer widget = targets.get(i);
         if (widget.getAnchor() != HudAnchor.NONE) {
            this.getAnchorGroup(widget.getAnchor()).getWidgets().remove(widget);
            this.appendWidget(HudAnchor.NONE, widget);
            widget.setAnchor(HudAnchor.NONE);
         }
         widget.resetSnapping();
         widget.setX(next.x(), true);
         widget.setY(next.y(), true);
         widget.updateDirections();
      }
      this.requestDirectionRefresh();
      this.finishLayoutEdit();
   }

   private void startGroupDrag(double x, double y) {
      List<HudWidgetRenderer> targets = List.copyOf(this.selection);
      List<HudGroupMove.Bounds> start = new ArrayList<>();
      for (HudWidgetRenderer widget : targets) {
         float[] size = widget.getDimensions();
         start.add(new HudGroupMove.Bounds(widget.getX(), widget.getY(), size[0], size[1]));
      }
      if (!Double.isFinite(x) || !Double.isFinite(y)) return;
      this.beginLayoutEdit();
      peerGuideX=peerGuideY=null;
      this.groupDrag = new GroupDrag(targets, List.copyOf(start), x, y, this.gridStep);
      this.groupDragMoved = false;
   }

   private boolean groupDragValid() {
      return this.groupDrag == null || this.groupDrag.targets().stream().allMatch(widget ->
         widget.isEnabled() && this.anchorGroups.stream().anyMatch(group -> group.getWidgets().contains(widget)));
   }

   private void updateGroupDrag(double pointerX, double pointerY) {
      GroupDrag drag = this.groupDrag;
      if (drag == null) return;
      if (!this.groupDragValid()) {
         this.cancelPendingLayoutGesture();
         return;
      }
      var window = ClientAccess.schizoMinecraft.getWindow();
      float width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
      List<HudGroupMove.Bounds> currentExtents = new ArrayList<>();
      for (int i = 0; i < drag.targets().size(); i++) {
         float[] size = drag.targets().get(i).getDimensions();
         var start = drag.start().get(i);
         currentExtents.add(new HudGroupMove.Bounds(start.x(), start.y(), size[0], size[1]));
      }
      var delta = dev.schizo.client.render.HudGroupDrag.plan(currentExtents, width, height,
         pointerX - drag.pointerX(), pointerY - drag.pointerY(), drag.gridStep());
      if (delta == null) {
         this.cancelPendingLayoutGesture();
         return;
      }
      peerGuideX=peerGuideY=null;
      if(drag.gridStep()==0 && (delta.x()!=0 || delta.y()!=0)) {
         var envelope=HudGroupMove.envelope(currentExtents);
         if(envelope!=null && envelope.width()>0 && envelope.height()>0) {
            float x=envelope.x()+delta.x(),y=envelope.y()+delta.y();
            float sx=HudWidgetSnap.position(HudWidgetSnap.resolve(x,envelope.width(),width,hud.getSafeX(),5F),envelope.width(),width,hud.getSafeX());
            float sy=HudWidgetSnap.position(HudWidgetSnap.resolve(y,envelope.height(),height,hud.getSafeY(),5F),envelope.height(),height,hud.getSafeY());
            if(!Float.isFinite(sx)||sx<0||(double)sx+envelope.width()>width) {
               peerGuideX=nearestPeer(drag.targets(),x,envelope.width(),width,true);
               sx=peerGuideX==null?x:peerGuideX.match().position();
            }
            if(!Float.isFinite(sy)||sy<0||(double)sy+envelope.height()>height) {
               peerGuideY=nearestPeer(drag.targets(),y,envelope.height(),height,false);
               sy=peerGuideY==null?y:peerGuideY.match().position();
            }
            var snapped=new HudGroupMove.Delta(sx-envelope.x(),sy-envelope.y());
            delta=dev.schizo.client.render.HudGroupDrag.acceptSnap(currentExtents,width,height,delta,snapped);
            if(delta.x()!=snapped.x()) peerGuideX=null;
            if(delta.y()!=snapped.y()) peerGuideY=null;
         }
      }
      if(!HudGroupMove.fits(currentExtents,width,height,delta)) {
         this.cancelPendingLayoutGesture();
         return;
      }
      if (delta.x() == 0 && delta.y() == 0 && !this.groupDragMoved) return;
      for (int i = 0; i < drag.targets().size(); i++) {
         HudWidgetRenderer widget = drag.targets().get(i);
         var start = drag.start().get(i);
         if (widget.getAnchor() != HudAnchor.NONE) {
            this.getAnchorGroup(widget.getAnchor()).getWidgets().remove(widget);
            this.appendWidget(HudAnchor.NONE, widget);
            widget.setAnchor(HudAnchor.NONE);
         }
         widget.resetSnapping();
         widget.setX(start.x() + delta.x(), true);
         widget.setY(start.y() + delta.y(), true);
         widget.updateDirections();
      }
      this.groupDragMoved = delta.x() != 0 || delta.y() != 0;
      // Returning to origin must restore original anchoring if released there.
      if (!this.groupDragMoved) {
         this.cancelLayoutEdit();
         this.beginLayoutEdit();
      }
      this.requestDirectionRefresh();
   }

   private void moveSelection(List<HudWidgetRenderer> targets, int dx, int dy) {
      var window = ClientAccess.schizoMinecraft.getWindow();
      float width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight();
      List<dev.schizo.client.render.HudGroupMove.Bounds> bounds = new ArrayList<>();
      for (HudWidgetRenderer widget : targets) {
         float[] size = widget.getDimensions();
         bounds.add(new dev.schizo.client.render.HudGroupMove.Bounds(widget.getX(), widget.getY(), size[0], size[1]));
      }
      var delta = dev.schizo.client.render.HudGroupMove.clamp(bounds, width, height, dx, dy);
      if (delta.x() == 0 && delta.y() == 0) return;
      this.beginLayoutEdit();
      for (int i = 0; i < targets.size(); i++) {
         HudWidgetRenderer widget = targets.get(i);
         var original = bounds.get(i);
         if (widget.getAnchor() != HudAnchor.NONE) {
            this.getAnchorGroup(widget.getAnchor()).getWidgets().remove(widget);
            this.appendWidget(HudAnchor.NONE, widget);
            widget.setAnchor(HudAnchor.NONE);
         }
         widget.resetSnapping();
         widget.setX(original.x() + delta.x(), true);
         widget.setY(original.y() + delta.y(), true);
         widget.updateDirections();
      }
      this.requestDirectionRefresh();
      this.finishLayoutEdit();
   }

   @Override
   protected void cancelTransientInput() {
      try {
         this.pressedToolbarAction = null;
         this.keyboardToolbarAction = null;
         this.toolbarHover.clear();
         this.cancelPendingLayoutGesture();
      } finally {
         super.cancelTransientInput();
      }
   }

   @Override
   public void removed() {
      this.selection.clear();
      super.removed();
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      try {
         if (!this.groupDragValid() || (this.draggedWidget != null && !this.draggedWidget.isEnabled())
            || (this.resizedWidget != null && !this.resizedWidget.isEnabled())) {
            this.cancelPendingLayoutGesture();
         }
         this.renderEditor(graphics, mouseX, mouseY, partialTick);
      } finally {
         RenderUtils.setRenderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private void renderEditor(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      PoseStack poseStack = GuiProjectionUtils.toPoseStack(graphics);
      RenderUtils.setRenderColor(
         1.0F,
         1.0F,
         1.0F,
         this.getTransitionOpacity()
      );
      hoverLabel.setVisible(false);
      this.mouseX = mouseX;
      this.mouseY = mouseY;
      float screenCenterX = graphics.guiWidth()
         / 2.0F;
      float screenCenterY = graphics.guiHeight()
         / 2.0F;
      Color guideColor = ColorUtils.withAlpha(
         Color.white,
         Math.round(255.0F * Math.max(0.0F, Math.min(1.0F, this.getTransitionOpacity())) * 0.18F)
      );
      GuiDrawUtils.fillRect(
         poseStack,
         screenCenterX
            - 0.5F,
         0.0F,
         screenCenterX
            + 0.5F,
         screenCenterY
            * 2.0F,
         guideColor
      );
      GuiDrawUtils.fillRect(
         poseStack,
         0.0F,
         screenCenterY
            - 0.5F,
         screenCenterX
            - 0.5F,
         screenCenterY
            + 0.5F,
         guideColor
      );
      GuiDrawUtils.fillRect(
         poseStack,
         screenCenterX
            + 0.5F,
         screenCenterY - 0.5F,
         screenCenterX
            * 2.0F,
         screenCenterY
            + 0.5F,
         guideColor
      );
      if (this.gridStep > 0) this.renderGrid(poseStack, graphics.guiWidth(), graphics.guiHeight());
      this.marginController
         .render(poseStack, mouseX, mouseY);
      this.renderWidgets(
         poseStack,
         mouseX,
         mouseY
      );
      if (this.draggedWidget != null && this.singleDragMoved && this.dragGridStep == 0) {
         HudWidgetRenderer widget = this.draggedWidget;
         this.snapWidget(graphics, poseStack, widget, widget.getDimensions());
      }

      if(groupDrag!=null && groupDragMoved && groupDrag.gridStep()==0) {
         List<HudGroupMove.Bounds> live=new ArrayList<>();
         for(HudWidgetRenderer member:groupDrag.targets()) {
            float[] size=member.getDimensions();
            live.add(new HudGroupMove.Bounds(member.getX(),member.getY(),size[0],size[1]));
         }
         var bounds=HudGroupMove.envelope(live);
         if(bounds!=null) {
            if(!renderPeerGuide(poseStack,bounds.x(),bounds.width(),peerGuideX,graphics.guiWidth(),true)) {
               peerGuideX=null;
               this.renderScreenSnapAxis(poseStack,bounds.x(),bounds.width(),graphics.guiWidth(),hud.getSafeX(),true);
            }
            if(!renderPeerGuide(poseStack,bounds.y(),bounds.height(),peerGuideY,graphics.guiHeight(),false)) {
               peerGuideY=null;
               this.renderScreenSnapAxis(poseStack,bounds.y(),bounds.height(),graphics.guiHeight(),hud.getSafeY(),false);
            }
         } else peerGuideX=peerGuideY=null;
      }
      this.pruneSelection();
      for (HudWidgetRenderer widget : this.selection) {
         float[] size = widget.getDimensions();
         float x = widget.getX(), y = widget.getY();
         if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(size[0]) || !Float.isFinite(size[1]) || size[0] <= 0 || size[1] <= 0) continue;
         Color edge = ColorUtils.withAlpha(ColorUtils.getThemeColor(), 180);
         GuiDrawUtils.fillRect(poseStack, x, y, x + size[0], y + 0.5F, edge);
         GuiDrawUtils.fillRect(poseStack, x, y + size[1] - 0.5F, x + size[0], y + size[1], edge);
         GuiDrawUtils.fillRect(poseStack, x, y, x + 0.5F, y + size[1], edge);
         GuiDrawUtils.fillRect(poseStack, x + size[0] - 0.5F, y, x + size[0], y + size[1], edge);
      }
      this.hoverLabelOpacity.setTarget(hoverLabel.isVisible());
      float labelOpacity = this.hoverLabelOpacity.updateAndGet();
      if (labelOpacity > 0F && hoverLabel.getText() != null) {
         FontRenderer font = FontRenderer.INSTANCE;
         float preferredX = hoverLabel.getX() + 10F * (1F - labelOpacity)
            * hoverLabel.getHorizontalDirection()
            * (dev.schizo.client.gui.UiMotionPolicy.isReducedMotion() ? 0F : 1F);
         // Include the shadow in the measured extent and clamp after animation.
         float labelX = dev.schizo.client.render.HudWidgetPosition.clampToViewport(
            preferredX, graphics.guiWidth(), font.getWidth(hoverLabel.getText()) + 1F);
         float labelY = dev.schizo.client.render.HudWidgetPosition.clampToViewport(
            hoverLabel.getY(), graphics.guiHeight(), font.getHeight() + 1F);
         font.drawWithShadow(
               poseStack,
               hoverLabel.getText(),
               labelX,
               labelY,
               ColorUtils.withAlpha(
                  Color.white,
                  (int)(
                     labelOpacity
                        * 255.0F
                  )
               )
            );
      }

      // Reserve the overlay's region before drawing or dragging the scrollable module panel.
      this.layoutModulePanel();
      super.render(graphics, mouseX, mouseY, partialTick);
      this.renderToolbar(graphics, mouseX, mouseY);
   }

   private HudToolbar.Layout toolbarLayout() {
      var window = ClientAccess.schizoMinecraft.getWindow();
      return HudToolbar.layout(window.getGuiScaledWidth(), window.getGuiScaledHeight(), this.toolbarVisible);
   }

   private ResizableHudWidgetRenderer selectedResizable() {
      if (this.selection.size() != 1) return null;
      return this.selection.getFirst() instanceof ResizableHudWidgetRenderer widget
         && widget.isEnabled() && widget.supportsResizing() ? widget : null;
   }

   private boolean handleToolbarKeyboard(KeyEvent event) {
      if (!this.toolbarLayout().visible() || this.closing || this.layoutHistory.hasPendingEdit()
         || this.draggedWidget != null || this.resizedWidget != null || this.groupDrag != null) {
         this.keyboardToolbarAction = null;
         return false;
      }
      int key=event.key();
      if (key==GLFW.GLFW_KEY_F6 && !KeyUtils.isControlDown() && !KeyUtils.isShiftDown()) {
         this.pruneSelection();
         if(this.keyboardToolbarAction!=null) this.keyboardToolbarAction=null;
         else this.moveToolbarFocus(1);
         return true;
      }
      if (this.keyboardToolbarAction==null) return false;
      if (key==GLFW.GLFW_KEY_ESCAPE) {
         this.keyboardToolbarAction=null;
         return true;
      }
      this.pruneSelection();
      switch(key) {
         case GLFW.GLFW_KEY_TAB -> this.moveToolbarFocus(KeyUtils.isShiftDown()?-1:1);
         case GLFW.GLFW_KEY_LEFT -> this.moveToolbarFocus(-1);
         case GLFW.GLFW_KEY_RIGHT -> this.moveToolbarFocus(1);
         case GLFW.GLFW_KEY_UP -> this.moveToolbarRowFocus(-1);
         case GLFW.GLFW_KEY_DOWN -> this.moveToolbarRowFocus(1);
         case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
            this.runToolbarAction(this.keyboardToolbarAction);
            if(this.keyboardToolbarAction!=null && !this.toolbarEnabled(this.keyboardToolbarAction)) this.moveToolbarFocus(1);
         }
      }
      // Do not let toolbar navigation also move or delete HUD widgets.
      return true;
   }

   private void moveToolbarFocus(int direction) {
      int current=this.keyboardToolbarAction==null?-1:this.keyboardToolbarAction.ordinal();
      int next=HudToolbar.nextEnabled(current,direction,HudToolbar.ACTIONS.length,
         index -> this.toolbarEnabled(HudToolbar.ACTIONS[index]));
      this.keyboardToolbarAction=next<0?null:HudToolbar.ACTIONS[next];
   }

   private void moveToolbarRowFocus(int direction) {
      int current = this.keyboardToolbarAction == null ? -1 : this.keyboardToolbarAction.ordinal();
      int next = HudToolbar.nextEnabledRow(current, direction, HudToolbar.ACTIONS.length,
         this.toolbarLayout().columns(), index -> this.toolbarEnabled(HudToolbar.ACTIONS[index]));
      this.keyboardToolbarAction = next < 0 ? null : HudToolbar.ACTIONS[next];
   }

   private boolean toolbarEnabled(HudToolbar.Action action) {
      if (this.closing || this.focusedSetting() != null || this.layoutHistory.hasPendingEdit()
         || this.draggedWidget != null || this.resizedWidget != null || this.groupDrag != null
         || this.marginController.active()) return false;
      if (action==HudToolbar.Action.POSITION) return this.selection.size()==1 && this.selection.getFirst().isEnabled();
      if (action.isScaleAction()) {
         var widget = this.selectedResizable();
         if (widget == null) return false;
         float current = widget.getSizeScale();
         return switch (action) {
            case SCALE_DOWN -> current > 0.5F;
            case SCALE_UP -> current < 2.0F;
            case SCALE_RESET -> Float.compare(current, 1.0F) != 0;
            default -> false;
         };
      }
      return action.enabled(this.selection.size(), this.layoutHistory.canUndo(), this.layoutHistory.canRedo());
   }

   private void runToolbarAction(HudToolbar.Action action) {
      this.pruneSelection();
      if (!this.toolbarEnabled(action)) return;
      switch (action) {
         case GRID -> this.gridStep = HudEditorGrid.next(this.gridStep);
         case UNDO -> this.undoLayoutEdit();
         case REDO -> this.redoLayoutEdit();
         case CLEAR -> this.selection.clear();
         case SCALE_DOWN, SCALE_RESET, SCALE_UP -> this.adjustSelectedScale(action);
         case POSITION -> this.openPositionEditor();
         default -> {
            if (action.mode != null) this.alignSelection(action.mode);
         }
      }
   }

   private void openPositionEditor() {
      if(this.layoutHistory.hasPendingEdit() || this.selection.size()!=1) return;
      HudWidgetRenderer widget=this.selection.getFirst();
      if(!widget.isEnabled()) return;
      var window=ClientAccess.schizoMinecraft.getWindow();
      int viewportWidth=window.getGuiScaledWidth(),viewportHeight=window.getGuiScaledHeight();
      float[] dimensions=widget.getDimensions();
      LayoutSnapshot expected=this.captureLayout();
      Object draftToken=this.layoutHistory.beginDraft();
      var resizable=widget instanceof ResizableHudWidgetRenderer candidate && candidate.supportsResizing()?candidate:null;
      List<String> metadata=List.of(
         "Enabled | Anchor: "+widget.getAnchor().name(),
         "Rendered: "+dimensions[0]+" × "+dimensions[1]+" GUI pixels | Read-only",
         "Relative: "+widget.getRelativeX()+", "+widget.getRelativeY()+" | "+widget.getHorizontalAlignment()+"/"+widget.getVerticalAlignment());
      ClientAccess.schizoMinecraft.setScreen(new HudPositionScreen(this,widget.getWidgetModule().getName(),
         widget.getX(),widget.getY(),Math.max(0,viewportWidth-dimensions[0]),Math.max(0,viewportHeight-dimensions[1]),
         metadata,resizable==null?null:resizable.getSizeScale(),
         position->this.applyExactPosition(widget,expected,draftToken,viewportWidth,viewportHeight,position),
         resizable==null?null:scale->this.applyExactScale(resizable,expected,draftToken,viewportWidth,viewportHeight,scale),
         ()->{
            if(widget.isEnabled() && this.getAnchorGroups().stream().anyMatch(group->group.getWidgets().contains(widget)))
               this.selection.add(widget);
         }));
   }

   private String applyExactPosition(HudWidgetRenderer widget,LayoutSnapshot expected,Object draftToken,
                                     int viewportWidth,int viewportHeight,HudPositionInput position) {
      var window=ClientAccess.schizoMinecraft.getWindow();
      if(!this.layoutHistory.ownsDraft(draftToken) || !widget.isEnabled()
         || window.getGuiScaledWidth()!=viewportWidth || window.getGuiScaledHeight()!=viewportHeight
         || !sameEditableLayout(expected, this.captureLayout())) return "Layout or viewport changed. Close and reopen Position.";
      var group=this.getAnchorGroup(widget.getAnchor());
      if(group==null || !group.getWidgets().contains(widget) || this.getAnchorGroup(HudAnchor.NONE)==null)
         return "Widget placement is unavailable.";
      float[] size=widget.getDimensions();
      if(!position.fits(viewportWidth,viewportHeight,size[0],size[1]))
         return "Position is outside the current widget bounds.";
      if(Float.compare(position.x(),widget.getX())==0 && Float.compare(position.y(),widget.getY())==0) return null;
      this.beginLayoutEdit();
      try {
         if(widget.getAnchor()!=HudAnchor.NONE) {
            group.getWidgets().remove(widget);
            this.appendWidget(HudAnchor.NONE, widget);
            widget.setAnchor(HudAnchor.NONE);
         }
         widget.resetSnapping();
         widget.setX(position.x(),true);
         widget.setY(position.y(),true);
         widget.updateDirections();
         this.requestDirectionRefresh();
         this.finishLayoutEdit();
         return null;
      } catch(RuntimeException failure) {
         return this.rollbackPropertyEdit("Position",failure);
      }
   }

   private String rollbackPropertyEdit(String operation,RuntimeException failure) {
      try {
         this.cancelLayoutEdit();
         return operation+" rejected; layout restored.";
      } catch(RuntimeException rollbackFailure) {
         if (failure != rollbackFailure) failure.addSuppressed(rollbackFailure);
         return operation+" failed and rollback was incomplete. Close and inspect the layout.";
      }
   }

   private String applyExactScale(ResizableHudWidgetRenderer widget,LayoutSnapshot expected,Object draftToken,
                                  int viewportWidth,int viewportHeight,float proposed) {
      var window=ClientAccess.schizoMinecraft.getWindow();
      if(!this.layoutHistory.ownsDraft(draftToken) || !widget.isEnabled() || !widget.supportsResizing()
         || window.getGuiScaledWidth()!=viewportWidth || window.getGuiScaledHeight()!=viewportHeight
         || !sameEditableLayout(expected, this.captureLayout())) return "Layout or viewport changed. Close and reopen Properties.";
      float current=widget.getSizeScale();
      if(Float.compare(current,proposed)==0) return null;
      var group=this.getAnchorGroup(widget.getAnchor());
      if(group==null || !group.getWidgets().contains(widget)) return "Widget placement is unavailable.";
      float[] size=widget.getDimensions();
      if(!HudPositionInput.scaleFits(current,proposed,widget.getX(),widget.getY(),size[0],size[1],
         viewportWidth,viewportHeight,widget.getAnchor()!=HudAnchor.NONE))
         return "Scale exceeds the current viewport bounds.";
      this.beginLayoutEdit();
      try {
         widget.setSizeScale(proposed);
         if(Float.compare(widget.getSizeScale(),proposed)!=0) throw new IllegalStateException("Scale was not accepted");
         this.requestDirectionRefresh();
         this.finishLayoutEdit();
         return null;
      } catch(RuntimeException failure) {
         return this.rollbackPropertyEdit("Scale",failure);
      }
   }

   private void adjustSelectedScale(HudToolbar.Action action) {
      var widget = this.selectedResizable();
      if (widget == null) return;
      float current = widget.getSizeScale();
      int points = KeyUtils.isShiftDown() ? 10 : 1;
      float next = action == HudToolbar.Action.SCALE_RESET ? 1.0F
         : dev.schizo.client.render.HudWidgetResize.adjustPercent(current, action == HudToolbar.Action.SCALE_UP ? points : -points);
      if (Float.compare(next, current) == 0) return;
      this.beginLayoutEdit();
      widget.setSizeScale(next);
      this.requestDirectionRefresh();
      this.finishLayoutEdit();
   }

   private void renderToolbar(GuiGraphics graphics, int mouseX, int mouseY) {
      HudToolbar.Layout layout = HudToolbar.layout(graphics.guiWidth(), graphics.guiHeight(), this.toolbarVisible);
      var font = ClientAccess.schizoMinecraft.font;
      if (!layout.visible()) {
         this.keyboardToolbarAction=null;
         this.toolbarHover.clear();
         String hint = "T: HUD tools | G: grid | Ctrl-click: select";
         if (graphics.guiWidth() >= font.width(hint) + 16 && graphics.guiHeight() >= 20)
            graphics.drawString(font, hint, 8, graphics.guiHeight() - 12, 0xffb8b9c7, true);
         return;
      }
      if (this.keyboardToolbarAction != null && !this.toolbarEnabled(this.keyboardToolbarAction)) {
         this.moveToolbarFocus(1);
      }
      StudioScreenTheme theme = StudioScreenTheme.current();
      graphics.fill(layout.x(), layout.y(), layout.x() + layout.width(), layout.y() + layout.height(), theme.panel());
      graphics.fill(layout.x(), layout.y(), layout.x() + layout.width(), layout.y() + 1, theme.accent());
      var resizable = this.selectedResizable();
      Integer scalePercent = resizable == null ? null : Math.round(resizable.getSizeScale() * 100);
      int headerWidth = layout.width() - 12;
      String title = HudToolbar.headerTitle(this.selection.size(), scalePercent, headerWidth, font::width);
      title = font.plainSubstrByWidth(title, headerWidth);
      int titleWidth = font.width(title);
      String hint = HudToolbar.headerHint(this.keyboardToolbarAction != null, headerWidth, titleWidth, font::width);
      graphics.drawString(font, title, layout.x() + 6, layout.y() + 6, 0xffeeeeef, false);
      if (!hint.isEmpty()) {
         graphics.drawString(font, hint, layout.x() + layout.width() - 6 - font.width(hint),
            layout.y() + 6, 0xffb8b9c7, false);
      }
      HudToolbar.Action hoveredAction=layout.hit(mouseX,mouseY);
      boolean showHelp=this.toolbarHover.ready(hoveredAction,System.nanoTime());
      int disabledSurface = HudToolbar.disabledSurface(theme);
      int disabledLabel = HudToolbar.disabledLabelColor(disabledSurface);
      for (HudToolbar.Action action : HudToolbar.ACTIONS) {
         HudToolbar.Cell cell = layout.cell(action);
         boolean enabled = this.toolbarEnabled(action);
         boolean hovered = enabled && hoveredAction == action;
         boolean keyboardFocused = enabled && action==this.keyboardToolbarAction;
         boolean active = action == HudToolbar.Action.GRID && this.gridStep > 0;
         boolean pressed = enabled && this.pressedToolbarAction == action && hovered;
         int surface = !enabled ? disabledSurface : pressed || active ? theme.selected() : hovered ? theme.hover() : theme.row();
         // Quiet inactive controls; reserve the accent stroke for actual focus.
         if (enabled && (hovered || keyboardFocused)) {
            graphics.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), theme.accent());
            graphics.fill(cell.x() + 1, cell.y() + 1, cell.x() + cell.width() - 1, cell.y() + cell.height() - 1, surface);
         } else {
            graphics.fill(cell.x(), cell.y(), cell.x() + cell.width(), cell.y() + cell.height(), surface);
         }
         String label = action == HudToolbar.Action.GRID ? "Grid " + (this.gridStep == 0 ? "off" : this.gridStep) : action.label;
         label = font.plainSubstrByWidth(label, cell.width() - 6);
         graphics.drawString(font, label, cell.x() + (cell.width() - font.width(label)) / 2,
            cell.y() + (cell.height() - font.lineHeight) / 2, enabled ? active ? theme.accent() : 0xffeeeeef : disabledLabel, false);
         if(enabled && (keyboardFocused || active)) graphics.fill(cell.x()+2,cell.y()+cell.height()-2,
            cell.x()+cell.width()-2,cell.y()+cell.height()-1,theme.accent());
      }
      HudToolbar.Action helpAction=showHelp?hoveredAction:this.keyboardToolbarAction;
      if(helpAction!=null && helpAction!=HudToolbar.Action.BACKGROUND) {
         var cell=layout.cell(helpAction);
         String help=helpAction.help()+(this.toolbarEnabled(helpAction)?"":"\nUnavailable for the current selection or edit state.");
         var lines=font.split(Component.literal(help),Math.min(250,graphics.guiWidth()-24));
         graphics.setTooltipForNextFrame(font,lines,showHelp?mouseX:cell.x()+cell.width()/2,showHelp?mouseY:cell.y());
      }
   }

   private void renderGrid(PoseStack poseStack, int width, int height) {
      int step = HudEditorGrid.visualStep(this.gridStep, Math.max(width, height));
      if (step <= 0) return;
      Color color = ColorUtils.withAlpha(ColorUtils.getThemeColor(), 35);
      for (int x = step; x < width; x += step) GuiDrawUtils.fillRect(poseStack, x, 0, x + 0.5F, height, color);
      for (int y = step; y < height; y += step) GuiDrawUtils.fillRect(poseStack, 0, y, width, y + 0.5F, color);
   }

   @Override
   public void renderBackgroundOverlay(PoseStack poseStack) {
   }

   public void requestDirectionRefresh() {
      this.directionsRefreshPending = true;
   }

   private HudWidgetRenderer findHoveredWidget(double x, double y) {
      for (int groupIndex = this.anchorGroups.size() - 1; groupIndex >= 0; groupIndex--) {
         List widgets = this.anchorGroups.get(groupIndex).getWidgets();
         for (int index = widgets.size() - 1; index >= 0; index--) {
            HudWidgetRenderer widget = (HudWidgetRenderer)widgets.get(index);
            if (widget.isEnabled() && (widget.isMouseOver(x, y)
               || widget instanceof ResizableHudWidgetRenderer resizable && resizable.isResizeHandleHovered(x, y))) {
               return widget;
            }
         }
      }
      return null;
   }

   private void layoutModulePanel() {
      var window = ClientAccess.schizoMinecraft.getWindow();
      double scale = GuiScaleUtils.calculateScaleMultiplier(this.guiScale);
      if (!Double.isFinite(scale) || scale <= 0) return;
      double width = window.getGuiScaledWidth() / scale;
      int height = HudToolbar.panelWorkspaceHeight(this.toolbarLayout(), window.getGuiScaledHeight(), scale);
      this.modulePanel.setWorkspaceHeight(height);
      if (this.centerPanelPending) {
         this.modulePanel.placeWithinViewport((int)(width / 2.0 - this.modulePanel.getWidth() * 1.5),
            (height - this.modulePanel.getHeight()) / 2, width, height);
         this.centerPanelPending = false;
      } else {
         this.modulePanel.placeWithinViewport(this.modulePanel.getX(), this.modulePanel.getY(), width, height);
      }
   }

   public List<HudAnchorGroup> getAnchorGroups() {
      return this.anchorGroups;
   }

}
