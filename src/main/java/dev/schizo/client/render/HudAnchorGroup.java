/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.options.HudAnchor;
import dev.schizo.client.profiling.EventProfiler;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

public class HudAnchorGroup implements ClientAccess, GuiElement {
   private final List widgets = new ArrayList();
   private final HudAnchor anchor;

   private static HUDModule hud() {
      return ClientContext.getModule(HUDModule.class);
   }

   public List getWidgets() {
      return this.widgets;
   }

   public HudAnchorGroup(HudAnchor anchor) {
      this.anchor = anchor;
   }

   private void prepareWidgetRender(float enabledProgress) {
      if (!HudWidgetRenderer.renderingHud
         && enabledProgress
            != 1.0F) {
         GuiDrawUtils.flush();
      }
   }

   private float getBottomMargin(HUDModule hud, boolean rightAligned) {
      float sideOffset = rightAligned
         ? hud.getBottomHudOffset()
         : hud.getChatInputOffset();
      return Mth.clamp(
         hud.getSafeY()
            + sideOffset,
         0.0F,
         16.0F
      );
   }

   private float calculateY(
      HUDModule hud, int screenHeight, float height, HudHorizontalAlignment horizontalAlignment, HudVerticalAlignment verticalAlignment
   ) {
      return switch (verticalAlignment) {
         case TOP -> hud.getSafeY()
            + (horizontalAlignment == HudHorizontalAlignment.RIGHT ? hud.getEffectIconOffset() : 0.0F);
         case BOTTOM -> screenHeight
            - height - this.getBottomMargin(hud, horizontalAlignment == HudHorizontalAlignment.RIGHT);
         case CENTER -> (screenHeight - height) / 2.0F;
         default -> throw new IllegalStateException("Unexpected value: " + verticalAlignment);
      };
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.widgets.isEmpty()) return;
      HUDModule hud = hud();
      var window = ClientAccess.schizoMinecraft.getWindow();
      int screenWidth = window.getGuiScaledWidth(), screenHeight = window.getGuiScaledHeight();
      poseStack.pushPose();
      try {
         boolean anchored = this.anchor != HudAnchor.NONE;
         boolean bottom = anchored && this.anchor.getVerticalAlignment() == HudVerticalAlignment.BOTTOM;
         float cursor = 0F;
         if (anchored) {
            // Measure every row before placing any row. Previously the next
            // row was clamped against its previous frame's dimensions.
            float totalHeight = 0F;
            float widest = 0F;
            for (int i = 0; i < this.widgets.size(); i++) {
               HudWidgetRenderer widget = (HudWidgetRenderer)this.widgets.get(i);
               this.measureWidget(widget);
               totalHeight += HudWidgetPosition.stackExtent(widget.getDimensions()[1]);
               widest = Math.max(widest, HudWidgetPosition.stackExtent(widget.getDimensions()[0]));
            }
            boolean right = this.anchor.getHorizontalAlignment() == HudHorizontalAlignment.RIGHT;
            float inset = bottom ? this.getBottomMargin(hud, right)
               : hud.getSafeY() + (right ? hud.getEffectIconOffset() : 0F);
            cursor = HudWidgetPosition.stackEdge(screenHeight, totalHeight, inset, bottom);
            // Editor geometry, hover targets and resize handles must share the
            // same coordinates. Apply parallax only to in-game presentation.
            if (HudWidgetRenderer.renderingHud) {
               var parallax = hud.getParallaxOffset();
               if (parallax.x != 0D || parallax.y != 0D) {
                  float left = HudWidgetPosition.clampToViewport(
                     this.calculateX(hud, screenWidth, widest, this.anchor.getHorizontalAlignment()), screenWidth, widest);
                  float top = bottom ? cursor - totalHeight : cursor;
                  poseStack.translate(
                     HudWidgetPosition.clampTranslation(parallax.x, screenWidth, left, widest),
                     HudWidgetPosition.clampTranslation(parallax.y, screenHeight, top, totalHeight), 0D);
               }
            }
         }

         for (int widgetIndex = 0; widgetIndex < this.widgets.size(); widgetIndex++) {
            HudWidgetRenderer widget = (HudWidgetRenderer)this.widgets.get(widgetIndex);
            if (!anchored) this.measureWidget(widget);
            float enabledProgress = widget.getEnabledProgress();
            boolean visible = widget.isEnabled() || enabledProgress > 0.0F;
            float[] size = widget.getDimensions();
            if (anchored) {
               float height = HudWidgetPosition.stackExtent(size[1]);
               widget.setX(this.calculateX(hud, screenWidth, size[0], this.anchor.getHorizontalAlignment()), true);
               widget.setY(bottom ? cursor - height : cursor, true);
               cursor += bottom ? -height : height;
            } else {
               this.layoutFreeWidget(hud, screenWidth, screenHeight, widget, size);
            }

            this.prepareWidgetRender(enabledProgress);
            if (visible) {
               RenderUtils.setRenderColor(1.0F, 1.0F, 1.0F, enabledProgress);
               try {
                  EventProfiler profiler = EventProfiler.GLOBAL;
                  if (HudWidgetRenderer.renderingHud && profiler.isEnabled()) {
                     EventProfiler.Epoch epoch = profiler.captureEpoch();
                     long startedAt = profiler.nanoTime();
                     Throwable renderFailure = null;
                     try {
                        widget.render(poseStack, mouseX, mouseY);
                     } catch (RuntimeException | Error failure) {
                        renderFailure = failure;
                        throw failure;
                     } finally {
                        try {
                           profiler.recordHudRender(widget.getProfilerHandle(), profiler.nanoTime() - startedAt, epoch);
                        } catch (RuntimeException | Error profilingFailure) {
                           if (renderFailure == null) throw profilingFailure;
                           if (renderFailure != profilingFailure) renderFailure.addSuppressed(profilingFailure);
                        }
                     }
                  } else {
                     widget.render(poseStack, mouseX, mouseY);
                  }
               } finally {
                  try {
                     this.prepareWidgetRender(enabledProgress);
                     if (!HudWidgetRenderer.renderingHud) {
                        RenderUtils.getEntityBuffers().endBatch(ClientRenderTypes.guiTriangles());
                     }
                  } finally {
                     RenderUtils.setRenderColor(1.0F, 1.0F, 1.0F, 1.0F);
                  }
               }
            }

         }
      } finally {
         poseStack.popPose();
      }
   }

   private void layoutFreeWidget(HUDModule hud, int screenWidth, int screenHeight, HudWidgetRenderer widget, float[] size) {
      HudHorizontalAlignment horizontalAlignment = widget.getHorizontalAlignment();
      HudVerticalAlignment verticalAlignment = widget.getVerticalAlignment();
      if (horizontalAlignment != HudHorizontalAlignment.FREE) {
         widget.setX(
            this.calculateX(hud, screenWidth, size[0], horizontalAlignment), true
         );
      }

      if (verticalAlignment != HudVerticalAlignment.FREE) {
         widget.setY(
            this.calculateY(hud, screenHeight, size[1], horizontalAlignment, verticalAlignment), true
         );
      }
   }

   private void measureWidget(HudWidgetRenderer widget) {
      widget.updateEnabledAnimation();
      if (widget.isEnabled() || widget.getEnabledProgress() > 0F) {
         widget.setDimensions(widget.calculateDimensions());
      } else {
         widget.useHiddenDimensions();
      }
   }

   private float calculateX(HUDModule hud, int screenWidth, float width, HudHorizontalAlignment horizontalAlignment) {
      return switch (horizontalAlignment) {
         case LEFT -> hud.getSafeX();
         case RIGHT -> screenWidth - width - hud.getSafeX();
         case CENTER -> screenWidth / 2.0F - width / 2.0F;
         default -> throw new IllegalStateException("Unexpected value: " + horizontalAlignment);
      };
   }

   public HudAnchor getAnchor() {
      return this.anchor;
   }

}
