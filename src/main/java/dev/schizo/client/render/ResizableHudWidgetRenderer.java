/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.ClientContext;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.Identifier;

public class ResizableHudWidgetRenderer extends HudWidgetRenderer {
   static {
      Identifier.fromNamespaceAndPath("schizo", "textures/triangle.png");
   }
   private final Setting<Float> sizeSetting = new NumberSetting<>(
      "Size",
      1.0F,
      0.5F,
      2.0F
   );
   private final FloatAnimation handleAnimation = new FloatAnimation();
   private final float[] sourceDimensions = new float[2];
   private final float[] scaledDimensions = new float[2];
   private boolean applyHudScale;
   private boolean resizingEnabled;

   private static HUDModule hudSettings() {
      return ClientContext.getModule(HUDModule.class);
   }

   private float getHudScaleMultiplier() {
      return this.applyHudScale ? hudSettings().getTextScale() : 1.0F;
   }

   public float getScale() {
      return this.sizeSetting.getValue() * this.getHudScaleMultiplier();
   }

   public float getSizeScale() {
      return this.sizeSetting.getValue();
   }

   public void setSizeScale(float scale) {
      this.sizeSetting.setValue(scale);
   }

   public HudWidgetResize.Gesture beginResize(double mouseX, double mouseY) {
      return new HudWidgetResize.Gesture(mouseX, mouseY, this.sourceDimensions[0],
         this.sourceDimensions[1], this.getHudScaleMultiplier(), this.getSizeScale());
   }

   public void resizeFrom(HudWidgetResize.Gesture gesture, double mouseX, double mouseY) {
      if (gesture == null) return;
      float current = this.getSizeScale();
      float next = gesture.scaleAt(mouseX, mouseY, current);
      if (next != current) this.setSizeScale(next);
   }

   public void resizeTo(double mouseX, double mouseY) {
      this.setSizeScale(HudWidgetResize.calculateScale(
         mouseX, mouseY, this.getX(), this.getY(), this.sourceDimensions[0], this.sourceDimensions[1],
         this.getSizeScale(), this.getHudScaleMultiplier()
      ));
   }

   public ResizableHudWidgetRenderer(HudWidgetModule widget) {
      super(widget);
   }

   @Override
   public float[] calculateDimensions() {
      float[] calculatedDimensions = this.widget.calculateDimensions();
      this.sourceDimensions[0] = calculatedDimensions[0];
      this.sourceDimensions[1] = calculatedDimensions[1];
      float scale = this.getScale();
      this.scaledDimensions[0] = this.sourceDimensions[0] * scale;
      this.scaledDimensions[1] = this.sourceDimensions[1] * scale;
      return this.scaledDimensions;
   }

   @Override
   public void render(PoseStack poses, double mouseX, double mouseY) {
      super.render(poses, mouseX, mouseY);
      float[] sourceDimensions = this.sourceDimensions;
      float scale = this.getScale();
      float handleExtent = HudWidgetResize.handleExtent(sourceDimensions[0] * scale, sourceDimensions[1] * scale);
      poses.pushPose();
      try {
         poses.scale(
            scale,
            scale,
            1.0F
         );
         poses.translate(
            this.getX()
               / scale,
            this.getY()
               / scale,
            0.0F
         );
         this.widget
            .renderContent(poses);
         if (!renderingHud
            && this.resizingEnabled && handleExtent > 0F && Float.isFinite(scale) && scale > 0F) {
            float localExtent = handleExtent / scale;
            boolean handleHovered = this.isResizeHandleHovered(mouseX, mouseY);
            var ui = dev.schizo.client.modules.client.UIModule.INSTANCE;
            long duration = dev.schizo.client.gui.UiMotionPolicy.durationMillis(180L, ui == null ? 1F : ui.getAnimationSpeed());
            if (ClientContext.getHudEditor().isResizing(this)) {
               this.handleAnimation
                  .setTarget(
                     0.6F,
                     duration
                  );
            } else if (handleHovered) {
               this.handleAnimation
                  .setTarget(
                     0.4F,
                     duration
                  );
            } else {
               this.handleAnimation
                  .setTarget(
                     0.2F,
                     duration
                  );
            }

            int handleColor = ColorUtils.toArgb(
               ColorUtils.getThemeColor(),
               this.handleAnimation
                     .getValue()
                  * ClientContext.getHudEditor()
                     .getTransitionOpacity()
            );
            VertexConsumer handleVertices = RenderUtils.getEntityBuffers()
               .getBuffer(ClientRenderTypes.guiTriangles());
            handleVertices.addVertex(
                  poses.last(),
                  sourceDimensions[0]
                     - localExtent,
                  sourceDimensions[1] + 0.0F,
                  0.0F
               )
               .setColor(handleColor);
            handleVertices.addVertex(poses.last(), sourceDimensions[0] + 0.0F, sourceDimensions[1] + 0.0F, 0.0F).setColor(handleColor);
            handleVertices.addVertex(
                  poses.last(),
                  sourceDimensions[0] + 0.0F,
                  sourceDimensions[1]
                     - localExtent,
                  0.0F
               )
               .setColor(handleColor);
         }

      } finally {
         poses.popPose();
      }
   }

   public boolean isResizeHandleHovered(double mouseX, double mouseY) {
      if (!this.resizingEnabled) {
         return false;
      }

      float[] dimensions = this.getDimensions();
      return HudWidgetResize.handleContains(mouseX, mouseY, this.getX(), this.getY(),
         dimensions[0], dimensions[1]);
   }

   public boolean supportsResizing() {
      return this.resizingEnabled;
   }

   public void enableResizing(HudWidgetModule widget) {
      this.resizingEnabled = true;
      widget.register(this.sizeSetting);
   }

   public void enableHudScale() {
      this.applyHudScale = true;
   }

}
