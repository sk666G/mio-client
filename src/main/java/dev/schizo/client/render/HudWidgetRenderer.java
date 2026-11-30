/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.gui.CursorType;
import dev.schizo.client.utils.math.FloatBounds;

import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.gui.screens.HudEditorScreen;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.profiling.EventProfiler;
import dev.schizo.client.modules.client.FontsModule;
import dev.schizo.client.settings.options.HudAnchor;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import net.minecraft.util.Mth;

public abstract class HudWidgetRenderer implements ClientAccess, GuiElement {

   private static final Color editorBackgroundColor = new Color(
      0,
      0,
      0,120);
   public static boolean renderingHud = false;
   protected final HudWidgetModule widget;
   private final EventProfiler.HudHandle profilerHandle;
   private final FloatAnimation selectionAnimation = new FloatAnimation();
   private final FloatAnimation enabledAnimation = new FloatAnimation();
   private HudAnchor anchor = HudAnchor.NONE;
   private HudHorizontalAlignment horizontalAlignment = HudHorizontalAlignment.FREE;
   private HudVerticalAlignment verticalAlignment = HudVerticalAlignment.FREE;
   private float relativeX = 0.5F;
   private float relativeY = 0.5F;
   private int horizontalDirection;
   private int verticalDirection;
   private final float[] dimensions = new float[2];
   private boolean selected;
   private final MonotonicHoverDelay hoverDelay = new MonotonicHoverDelay(300_000_000L);

   @Override
   public int getHeight() {
      int height = FontRenderer.INSTANCE
         .getHeight();
      if (FontsModule.INSTANCE.isToggled()) {
         height--;
      }

      return height;
   }

   public boolean isSelected() {
      return this.selected;
   }

   public void setSelected(boolean selected) {
      if (this.selected != selected) {
         var ui = dev.schizo.client.modules.client.UIModule.INSTANCE;
         this.selectionAnimation.setTarget(selected,
            dev.schizo.client.gui.UiMotionPolicy.durationMillis(180L, ui == null ? 1F : ui.getAnimationSpeed()));
         this.selected = selected;
      }
   }

   public float getY() {
      float screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
      return HudWidgetPosition.clampToViewport(
         this.relativeY * screenHeight,
         screenHeight,
         this.getDimensions()[1]
      );
   }

   public float[] getDimensions() {
      return this.dimensions;
   }

   public float getX() {
      float screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
      return HudWidgetPosition.clampToViewport(
         this.relativeX * screenWidth,
         screenWidth,
         this.getDimensions()[0]
      );
   }

   public float getEnabledProgress() {
      return this.enabledAnimation
         .getValue();
   }

   protected HudWidgetRenderer(HudWidgetModule widget) {
      this.widget = widget;
      this.profilerHandle = EventProfiler.GLOBAL.registerHudWidget(widget.getName());
   }

   public EventProfiler.HudHandle getProfilerHandle() {
      return this.profilerHandle;
   }

   public void updateSnapping(float screenWidth, float screenHeight, float snapDistance) {
      float x = this.getX();
      float y = this.getY();
      float width = this.dimensions[0];
      float height = this.dimensions[1];
      float centerX = x
         + width
            / 2.0F;
      float centerY = y
         + height
            / 2.0F;
      this.resetSnapping();
      if (x < snapDistance) {
         this.setHorizontalAlignment(HudHorizontalAlignment.LEFT);
      } else if (x + width > screenWidth - snapDistance) {
         this.setHorizontalAlignment(HudHorizontalAlignment.RIGHT);
      } else if (Math.abs(
            centerX
               - screenWidth
                  / 2.0F
         )
         <= snapDistance) {
         this.setHorizontalAlignment(HudHorizontalAlignment.CENTER);
      }

      if (y < snapDistance) {
         this.setVerticalAlignment(HudVerticalAlignment.TOP);
      } else if (y + height > screenHeight - snapDistance) {
         this.setVerticalAlignment(HudVerticalAlignment.BOTTOM);
      } else if (Math.abs(
            centerY
               - screenHeight
                  / 2.0F
         )
         <= snapDistance) {
         this.setVerticalAlignment(HudVerticalAlignment.CENTER);
      }
   }

   public float getRelativeY() {
      return this.relativeY;
   }

   public abstract float[] calculateDimensions();

   @Override
   public void render(PoseStack poses, double mouseX, double mouseY) {
      float[] size = this.getDimensions();
      boolean hovered = !renderingHud && this.isMouseOver(mouseX, mouseY);
      if (hovered && !this.selected) {
         if (this.hoverDelay.hasElapsed(System.nanoTime())) {
            float labelX = this.getHorizontalDirection() == 1
               ? this.getX()
                  + size[0]
                  + 2.0F
               : this.getX()
                  - 2.0F
                  - FontRenderer.INSTANCE
                     .getWidth(
                        this.widget.getName()
                     );
            HudEditorScreen.hoverLabel
               .show(
                  this.widget.getName(),
                  labelX,
                  this.getY(),
                  this.getHorizontalDirection()
               );
         }
      } else {
         this.hoverDelay.reset();
      }

      if (!renderingHud) {
         if (hovered) {
            ClientScreen.cursor = CursorType.POINTER;
         }

         float x = this.getX();
         float y = this.getY();
         float editorScale = RenderUtils.getRenderColor()[3]
            / 255.0F;
         float backgroundAlpha = ClientContext.getHudEditor()
               .getTransitionOpacity()
            * editorScale
            * editorBackgroundColor.getAlpha()
            / 255.0F;
         GuiDrawUtils.fillRect(
            poses,
            x,
            y,
            x
               + Math.max(
                  size[0],
                  4.0F
               ),
            y
               + Math.max(
                  size[1],
                  4.0F
               ),
            ColorUtils.toArgb(
               editorBackgroundColor, backgroundAlpha
            )
         );
         float selectionProgress = this.selectionAnimation
            .getValue();
         if (selectionProgress > 0.0F) {
            GuiDrawUtils.drawRectOutline(
               poses,
               x
                  - 1.0F,
               y
                  - 1.0F,
               x
                  + Math.max(
                     size[0],
                     4.0F
                  ),
               y + Math.max(size[1], 4.0F),
               ColorUtils.withAlpha(
                  ColorUtils.getThemeColor(),
                  (int)(
                     selectionProgress
                        * 255.0F
                  )
               )
            );
         }

         if (editorScale
            != 1.0F) {
            GuiDrawUtils.flush();
         }
      }
   }

   public void setAnchor(HudAnchor anchor) {
      this.anchor = anchor;
   }

   public void setHorizontalAlignment(HudHorizontalAlignment alignment) {
      this.horizontalAlignment = alignment;
   }

   public boolean isEnabled() {
      return this.widget.isToggled();
   }

   public void setDimensions(float[] dimensions) {
      this.dimensions[0] = dimensions[0];
      this.dimensions[1] = dimensions[1];
   }

   /** Resets and returns this renderer's private zero-size dimensions while it is not visible. */
   public float[] useHiddenDimensions() {
      this.dimensions[0] = 0.0F;
      this.dimensions[1] = 0.0F;
      return this.dimensions;
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      float[] size = this.getDimensions();
      return mouseX >= this.getX()
         && mouseX
            <= this.getX()
               + Math.max(
                  size[0],
                  4.0F
               )
         && mouseY >= this.getY()
         && mouseY
            <= this.getY()
               + Math.max(
                  size[1],
                  4.0F
               );
   }

   public void setX(float x, boolean screenCoordinates) {
      if (screenCoordinates) {
         float screenWidth = ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth();
         this.relativeX = HudWidgetPosition.toNormalizedPosition(
            x,
            screenWidth,
            this.getDimensions()[0]
         );
      } else {
         this.relativeX = Mth.clamp(
            x,
            0.0F,
            1.0F
         );
      }
   }

   public void setVerticalAlignment(HudVerticalAlignment alignment) {
      this.verticalAlignment = alignment;
   }

   public float getContentY(float contentHeight) {
      return this.getVerticalDirection() == -1
         ? this.getY()
            + this.dimensions[1]
            - contentHeight
         : this.getY();
   }

   public float getContentX(float contentWidth) {
      if (this.anchor == HudAnchor.TOP_CENTER) {
         return this.getX()
            + this.dimensions[0]
               / 2.0F
            - contentWidth
               / 2.0F;
      } else {
         return this.getHorizontalDirection() == -1
            ? this.getX()
               + this.dimensions[0]
               - contentWidth
            : this.getX();
      }
   }

   public void setY(float y, boolean screenCoordinates) {
      if (screenCoordinates) {
         float screenHeight = ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight();
         this.relativeY = HudWidgetPosition.toNormalizedPosition(
            y,
            screenHeight,
            this.getDimensions()[1]
         );
      } else {
         this.relativeY = Mth.clamp(
            y,
            0.0F,
            1.0F
         );
      }
   }

   public FloatBounds getBounds() {
      return FloatBounds.fromPositionAndSize(
         this.getX(),
         this.getY(),
         this.dimensions[0],
         this.dimensions[1]
      );
   }

   public HudAnchor getAnchor() {
      return this.anchor;
   }

   public HudHorizontalAlignment getHorizontalAlignment() {
      return this.horizontalAlignment;
   }

   public HudVerticalAlignment getVerticalAlignment() {
      return this.verticalAlignment;
   }

   public int getVerticalDirection() {
      if (this.verticalDirection == 0) {
         this.updateDirections();
      }

      return this.verticalDirection;
   }

   public HudWidgetModule getWidgetModule() {
      return this.widget;
   }

   public void resetSnapping() {
      this.horizontalAlignment = HudHorizontalAlignment.FREE;
      this.verticalAlignment = HudVerticalAlignment.FREE;
   }

   public int getHorizontalDirection() {
      if (this.horizontalDirection == 0) {
         this.updateDirections();
      }

      return this.horizontalDirection;
   }

   public void updateDirections() {
      this.horizontalDirection = this.getX()
               + this.dimensions[0]
                  / 2.0F
            > ClientAccess.schizoMinecraft.getWindow().getGuiScaledWidth()
               / 2.0F
         ? -1
         : 1;
      this.verticalDirection = this.getY()
               + this.dimensions[1]
                  / 2.0F
            > ClientAccess.schizoMinecraft.getWindow().getGuiScaledHeight()
               / 2.0F
         ? -1
         : 1;
   }

   public float getRelativeX() {
      return this.relativeX;
   }

   public void updateEnabledAnimation() {
      this.enabledAnimation
         .setTarget(
            this.isEnabled()
               ? 1.0F
               : 0.0F,
            250L
         );
   }

}
