/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import dev.schizo.client.ClientAccess;

import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.awt.Color;
import net.minecraft.CrashReport;
import net.minecraft.ReportedException;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class GuiDrawUtils implements ClientAccess {
   static final MeshBuffer quadBuffer = MeshBuffer.create();
   static final MeshBuffer lineBuffer = MeshBuffer.create();
   static float lineWidth = 1.0F;

   public static void flush() {
      flush(true);
   }

   public static VertexConsumer getLineVertices() {
      return lineBuffer;
   }

   private GuiDrawUtils() {
   }

   static {
      quadBuffer.setFormat(
         Mode.QUADS, DefaultVertexFormat.POSITION_COLOR
      );
      lineBuffer.setFormat(
         Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH
      );
   }

   private static void fillVerticalStrip(
      PoseStack poseStack, float x, float top, float bottom, float thickness, Color color
   ) {
      fillRect(poseStack, x, top + thickness, x + thickness, bottom, color);
   }

   private static void drawTexturedQuad(
      PoseStack poseStack, Identifier texture, int left, int right, int top, int bottom, float minU, float maxU, float minV, float maxV, int color
   ) {
      RenderType renderType = ClientRenderTypes.image(texture, false);
      Matrix4f matrix = poseStack.last().pose();
      VertexConsumer vertices = ClientAccess.schizoMinecraft.renderBuffers()
         .bufferSource()
         .getBuffer(renderType);
      vertices.addVertex(matrix, left, top, 0.0F).setUv(minU, minV).setColor(color);
      vertices.addVertex(matrix, left, bottom, 0.0F).setUv(minU, maxV).setColor(color);
      vertices.addVertex(matrix, right, bottom, 0.0F).setUv(maxU, maxV).setColor(color);
      vertices.addVertex(matrix, right, top, 0.0F).setUv(maxU, minV).setColor(color);
   }

   public static void drawItem(
      PoseStack poseStack, ItemStack stack, float x, float y, float z
   ) {
      drawItem(poseStack, stack, x, y, z, true);
   }

   public static void drawTexture(
      PoseStack poseStack, Identifier texture, int x, int y, float u, float v, int width, int height, int regionWidth, int regionHeight, int textureWidth, int textureHeight, int color
   ) {
      drawTexturedQuad(
         poseStack, texture, x, x + width, y, y + height, (u + 0.0F) / textureWidth, (u + regionWidth) / textureWidth, (v + 0.0F) / textureHeight, (v + regionHeight) / textureHeight, color
      );
   }

   public static void drawTexture(
      PoseStack poseStack, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight, int color
   ) {
      drawTexture(
         poseStack, texture, x, y, u, v, width, height, width, height, textureWidth, textureHeight, color
      );
   }

   public static void drawItem(
      PoseStack poseStack, ItemStack stack, float x, float y, float z, boolean flushItemBuffers
   ) {
      if (!stack.isEmpty()) {
         ItemStackRenderState renderState = new ItemStackRenderState();
         SubmitNodeStorage submitNodes = ClientAccess.schizoMinecraft.gameRenderer.getSubmitNodeStorage();
         ClientAccess.schizoMinecraft.getItemModelResolver()
            .updateForTopItem(
               renderState,
               stack,
               ItemDisplayContext.GUI,
               ClientAccess.schizoMinecraft.level,
               null,
               0
            );
         int depthScale = 1;
         if (renderState.usesBlockLight()) {
            ClientAccess.schizoMinecraft.gameRenderer
               .getLighting()
               .setupFor(Entry.ITEMS_3D);
            depthScale = 16;
         } else {
            ClientAccess.schizoMinecraft.gameRenderer
               .getLighting()
               .setupFor(Entry.ITEMS_FLAT);
         }

         poseStack.pushPose();
         try {
            poseStack.translate(x + 8.0F, y + 8.0F, 150.0F + z);
            poseStack.scale(16.0F, -16.0F, depthScale);
            renderState.submit(
               poseStack,
               submitNodes,
               15728880,
               OverlayTexture.NO_OVERLAY,
               0
            );
            if (flushItemBuffers) {
               RenderUtils.INSTANCE
                  .flushEntities();
            }
         } catch (Throwable failure) {
            throw new ReportedException(CrashReport.forThrowable(failure, "Rendering item"));
         } finally {
            poseStack.popPose();
         }
      }
   }

   public static void drawDurabilityBar(
      PoseStack poseStack, ItemStack stack, float x, float y
   ) {
      if (stack.isBarVisible()) {
         float barX = x + 2.0F;
         float barY = y + 13.0F;
         poseStack.pushPose();
         try {
            poseStack.translate(0.0F, 0.0F, 1.0F);
            fillRect(
               poseStack, barX, barY, barX + 13.0F, barY + 2.0F, Color.black
            );
            fillRect(
               poseStack, barX, barY, barX + stack.getBarWidth(), barY + 1.0F, ARGB.opaque(stack.getBarColor())
            );
         } finally {
            poseStack.popPose();
         }
      }
   }

   public static void fillGradientRect(
      Matrix4f matrix, float x, float y, float width, float height, int topLeftColor, int topRightColor, int bottomRightColor, int bottomLeftColor
   ) {
      float right = x + width;
      float bottom = y + height;
      quadBuffer.addVertex(matrix, x, bottom, 0.0F)
         .setColor(bottomLeftColor);
      quadBuffer.addVertex(matrix, right, bottom, 0.0F)
         .setColor(bottomRightColor);
      quadBuffer.addVertex(matrix, right, y, 0.0F)
         .setColor(topRightColor);
      quadBuffer.addVertex(matrix, x, y, 0.0F)
         .setColor(topLeftColor);
   }

   public static void fillHorizontalGradient(
      Matrix4f matrix, float x, float y, float width, float height, int... colors
   ) {
      if (colors.length >= 2) {
         float segmentWidth = width / colors.length;
         float bottom = y + height;

         for (int index = 1; index < colors.length; index++) {
            float segmentEnd = index == colors.length - 1 ? width : segmentWidth * index;
            float left = x + segmentWidth * (index - 1);
            float right = x + segmentEnd;
            int rightColor = colors[index];
            int leftColor = colors[index - 1];
            quadBuffer.addVertex(matrix, right, y, 0.0F)
               .setColor(rightColor);
            quadBuffer.addVertex(matrix, left, y, 0.0F)
               .setColor(leftColor);
            quadBuffer.addVertex(matrix, left, bottom, 0.0F)
               .setColor(leftColor);
            quadBuffer.addVertex(matrix, right, bottom, 0.0F)
               .setColor(rightColor);
         }
      }
   }

   public static void drawText(
      PoseStack poseStack, String text, int x, int y, int color, boolean shadow
   ) {
      ClientAccess.schizoMinecraft.font
         .drawInBatch(
            text,
            x,
            y,
            color,
            shadow,
            poseStack.last().pose(),
            AtlasTextRenderer.sharedBufferSource(),
            DisplayMode.NORMAL,
            0,
            15728880
         );
   }

   public static void drawLineRect(
      PoseStack poseStack, float left, float top, float right, float bottom, Color color
   ) {
      int packedColor = color.hashCode();
      if (color.getAlpha() != 0) {
         PoseStack.Pose pose = poseStack.last();
         float width = lineWidth;
         VertexGeometry.appendLine(lineBuffer, pose, left, bottom, 0.0F, right, bottom, 0.0F, width, packedColor);
         VertexGeometry.appendLine(lineBuffer, pose, right, bottom, 0.0F, right, top, 0.0F, width, packedColor);
         VertexGeometry.appendLine(lineBuffer, pose, right, top, 0.0F, left, top, 0.0F, width, packedColor);
         VertexGeometry.appendLine(lineBuffer, pose, left, top, 0.0F, left, bottom, 0.0F, width, packedColor);
      }
   }

   public static void drawRectOutline(
      PoseStack poseStack, float left, float top, float right, float bottom, Color color
   ) {
      fillHorizontalStrip(poseStack, left, right, top, 1.0F, color);
      fillVerticalStrip(poseStack, right, top, bottom, 1.0F, color);
      fillHorizontalStrip(poseStack, left, right, bottom, 1.0F, color);
      fillVerticalStrip(poseStack, left, top, bottom, 1.0F, color);
   }

   public static void drawItemCooldown(
      PoseStack poseStack, ItemStack stack, float x, float y
   ) {
      LocalPlayer player = ClientAccess.schizoMinecraft.player;
      float partialTick = ClientAccess.schizoMinecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
      float cooldown = player == null ? 0.0F : player.getCooldowns().getCooldownPercent(stack, partialTick);
      if (cooldown > 0.0F) {
         float top = y + Mth.floor(16.0F * (1.0F - cooldown));
         float bottom = top + Mth.ceil(16.0F * cooldown);
         fillRect(
            poseStack,
            x,
            top,
            x + 16.0F,
            bottom,
            0x7FFFFFFF
         );
      }
   }

   public static void fillRect(
      PoseStack poseStack, float left, float top, float right, float bottom, int color
   ) {
      if (ARGB.alpha(color) != 0) {
         Matrix4f matrix = poseStack.last().pose();
         quadBuffer.addVertex(matrix, left, bottom, 0.0F).setColor(color);
         quadBuffer.addVertex(matrix, right, bottom, 0.0F).setColor(color);
         quadBuffer.addVertex(matrix, right, top, 0.0F).setColor(color);
         quadBuffer.addVertex(matrix, left, top, 0.0F).setColor(color);
      }
   }

   public static void fillVerticalGradient(
      PoseStack poseStack, float x, float y, float width, float height, int topColor, int bottomColor
   ) {
      fillGradientRect(
         poseStack.last().pose(), x, y, width, height, topColor, topColor, bottomColor, bottomColor
      );
   }

   public static void fillRect(
      PoseStack poseStack, float left, float top, float right, float bottom, Color color
   ) {
      fillRect(poseStack, left, top, right, bottom, color.hashCode());
   }

   private static void fillHorizontalStrip(
      PoseStack poseStack, float left, float right, float y, float thickness, Color color
   ) {
      fillRect(poseStack, left, y, right + thickness, y + thickness, color);
   }

   public static void fillHorizontalGradient(
      PoseStack poseStack, float x, float y, float width, float height, int leftColor, int rightColor
   ) {
      fillGradientRect(
         poseStack.last().pose(), x, y, width, height, leftColor, rightColor, rightColor, leftColor
      );
   }

   /** Submit a self-contained GUI batch; partial geometry must not escape a failed producer. */
   public static void flushBatch(Runnable produce) {
      flush(true);
      RenderType previousRenderType = MeshDrawContext.getRenderType();
      RenderFailureCleanup.run(produce,
         quadBuffer::discardPending, lineBuffer::discardPending, AtlasTextRenderer::discardPending,
         () -> MeshDrawContext.setRenderType(previousRenderType));
      flush(true);
   }

   public static void flush(boolean flushText) {
      flush(ClientRenderTypes.gui(), flushText);
   }

   public static void flush(RenderType quadRenderType, boolean flushText) {
      RenderType previousRenderType = MeshDrawContext.getRenderType();
      try {
         MeshDrawContext.setRenderType(quadRenderType);
         quadBuffer.draw();
         MeshDrawContext.setRenderType(ClientRenderTypes.worldLines());
         lineBuffer.draw();
         if (flushText) {
            FontRenderer.INSTANCE.flush();
         }
      } catch (RuntimeException | Error failure) {
         RenderFailureCleanup.suppress(failure,
            quadBuffer::discardPending,
            lineBuffer::discardPending,
            AtlasTextRenderer::discardPending,
            () -> MeshDrawContext.setRenderType(previousRenderType));
         throw failure;
      }
   }

}
