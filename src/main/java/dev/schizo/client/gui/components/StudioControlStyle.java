package dev.schizo.client.gui.components;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import java.awt.Color;

/** Low-cost docked control primitives; no textures, shaders or separate render targets. */
final class StudioControlStyle {
   private static final Color TRACK = new Color(58, 60, 69, 240);
   private static final Color THUMB = new Color(242, 243, 246);
   private static final FittedLabelCache LABELS = new FittedLabelCache(512);
   private StudioControlStyle() {}

   static void softRect(PoseStack pose, float x, float y, float w, float h, Color color) {
      softRect(pose, x, y, w, h, color.hashCode());
   }

   /** Same three-quad geometry without allocating a temporary alpha-adjusted Color. */
   static void softRect(PoseStack pose, float x, float y, float w, float h, int color) {
      if (w <= 0 || h <= 0) return;
      float inset = Math.min(2.0F, Math.min(w, h) / 3.0F);
      GuiDrawUtils.fillRect(pose, x + inset, y, x + w - inset, y + h, color);
      GuiDrawUtils.fillRect(pose, x, y + inset, x + inset, y + h - inset, color);
      GuiDrawUtils.fillRect(pose, x + w - inset, y + inset, x + w, y + h - inset, color);
   }

   static void toggle(PoseStack pose, float x, float y, float progress, Color accent) {
      float p = StudioControlGeometry.clampProgress(progress);
      // Stable toggles can use the existing endpoint colors without allocating a blend.
      Color track = p <= 0F ? TRACK : p >= 1F ? accent : ColorUtils.blend(accent, TRACK, p);
      softRect(pose, x, y, 25, 10, track);
      float thumb = StudioControlGeometry.thumbLeft(x + 2, 21, 6, p);
      softRect(pose, thumb, y + 2, 6, 6, THUMB);
   }

   static void slider(PoseStack pose, float x, float y, float width, float progress, Color accent) {
      if (width <= 0) return;
      float p = StudioControlGeometry.clampProgress(progress);
      softRect(pose, x, y, width, 2, TRACK);
      softRect(pose, x, y, width * p, 2, accent);
      float thumbWidth = Math.min(4, width);
      softRect(pose, StudioControlGeometry.thumbLeft(x, width, thumbWidth, p), y - 1, thumbWidth, 4, THUMB);
   }

   static float measureText(String text) {
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      return LABELS.width(text, identity, font::getWidth);
   }

   static float measureTextOrNaN(String text) {
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      return LABELS.widthOrNaN(text, identity, font::getWidth);
   }

   static String fitText(String text,float width) {
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      return LABELS.fit(text, width, identity, font::getWidth);
   }
}
