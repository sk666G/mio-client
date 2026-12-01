/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.HudWidgetRenderer;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.client.HUDModule;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.Collections;
import java.util.List;

public class HudTextListRenderer extends HudWidgetRenderer {

   private final List<? extends HudTextRow> rows;
   private final float[] dimensionBuffer = new float[2];

   public HudTextListRenderer(HudWidgetModule widget, HudTextRow row) {
      this(widget, Collections.singletonList(row));
   }

   public HudTextListRenderer(HudWidgetModule widget, List<? extends HudTextRow> rows) {
      super(widget);
      this.rows = rows;
   }

   @Override
   public float[] calculateDimensions() {
      float height = 0.0F;
      float width = 0.0F;
      int rowHeight = this.getHeight();
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = null;
      boolean sampledIdentity = false;
      for (HudTextRow row : this.rows) {
         row.updateVisibility();
         if (row.getVisibility()
            != 0.0F) {
            if (!sampledIdentity) {
               // Vanilla font objects may survive resource reloads; cache only
               // a stable custom atlas token, and never dynamic name substitution.
               identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
               sampledIdentity = true;
            }
            float textWidth = row.measureTextWidth(font, identity);
            height += HudTextRow.rowAdvance(rowHeight, row.getEasedVisibility());
            if (textWidth > width) {
               width = textWidth;
            }
         }
      }
      if (!renderingHud && width == 0.0F) {
         width = 50.0F;
         height = rowHeight;
      }
      HUDModule hudSettings = MixinModuleRegistry.gameHud;
      float scale = hudSettings.getTextScale();
      width *= scale;
      height *= scale;
      this.dimensionBuffer[0] = width;
      this.dimensionBuffer[1] = height;
      return this.dimensionBuffer;
   }

   @Override
   public void render(PoseStack poses, double mouseX, double mouseY) {
      super.render(poses, mouseX, mouseY);
      HUDModule hudSettings = MixinModuleRegistry.gameHud;
      float scale = hudSettings.getTextScale();
      int rowHeight = this.getHeight();
      boolean smoothWidth = hudSettings.smoothWidthSetting.getValue();
      boolean shadow = hudSettings.shouldDrawTextShadow();
      var horizontalDirection = this.getHorizontalDirection();
      var verticalDirection = this.getVerticalDirection();
      float rowY = this.getContentY(rowHeight * scale);
      float widgetX = this.getX();
      for (HudTextRow row : this.rows) {
         float easedVisibility = row.getEasedVisibility();
         if (row.getVisibility() != 0.0F) {
            poses.pushPose();
            try {
               Color rowColor = this.getRowColor(rowY, row);
               float animatedWidth = row.prepareRenderWidth(smoothWidth) * scale;
               float hiddenWidth = animatedWidth * (1.0F - easedVisibility);
               poses.translate(
                  this.getContentX(animatedWidth, widgetX)
                     - hiddenWidth * horizontalDirection,
                  rowY,
                  0.0F
               );
               if (scale != 1.0F) poses.scale(scale, scale, 1.0F);
               row.renderRow(poses, 0.0F, 0.0F, rowColor, shadow);
               rowY += HudTextRow.rowAdvance(rowHeight, easedVisibility) * verticalDirection * scale;
            } finally {
               poses.popPose();
            }
         }
      }
   }

   public Color getRowColor(float rowPosition, HudTextRow row) {
      return this.widget
         .getHudColor(rowPosition);
   }

   public List<? extends HudTextRow> getRows() {
      return this.rows;
   }

}
