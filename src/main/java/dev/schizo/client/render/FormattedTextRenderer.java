/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

public final class FormattedTextRenderer implements FormattedCharSink {
   private final int brightness;
   private final FontAtlas atlas;
   private final int baseColor;
   private final PoseStack poses;
   private float cursorX;
   private float cursorY;
   private Style lastStyle;
   private int lastColor;
   private boolean posePushed;
   private boolean batchStarted;

   public FormattedTextRenderer(PoseStack poses, int baseColor, float brightness, FontAtlas atlas) {
      this.poses = poses;
      this.baseColor = baseColor;
      this.brightness = (int)(brightness * 255.0F);
      this.atlas = atlas;
   }

   /** Styles are immutable; consecutive glyphs commonly share the same instance. */
   int colorForStyle(Style style) {
      if (this.lastStyle == style && style != null) return this.lastColor;
      TextColor textColor = style.getColor();
      int color = textColor == null
         ? this.baseColor
         : ARGB.color(ARGB.alpha(this.baseColor), textColor.getValue());
      if (this.brightness != 255) {
         color = ColorUtils.modulateRgb(color, this.brightness, this.brightness, this.brightness);
      }
      this.lastStyle = style;
      this.lastColor = color;
      return color;
   }

   @Override
   public boolean accept(int index, Style style, int codePoint) {
      // Empty sequences never need a pose transform or ownership of glyph geometry.
      if (!this.batchStarted) {
         this.poses.pushPose();
         this.posePushed = true;
         this.poses.translate(FontRenderer.getTranslate(), FontRenderer.getShift(), 0.0F);
         this.poses.scale(0.25F, 0.25F, 1.0F);
         AtlasTextRenderer.beginGlyphBatch(this.atlas);
         this.batchStarted = true;
      }
      int color = this.colorForStyle(style);
      this.cursorX += this.atlas.drawGlyph(
         this.poses, AtlasTextRenderer.glyphMesh, codePoint,
         this.cursorX, this.cursorY, color
      );
      return true;
   }

   int draw(FormattedCharSequence sequence, float x, float y) {
      if (sequence == null) {
         return 0;
      }
      this.cursorX = x * 4.0F;
      this.cursorY = y * 4.0F;
      this.posePushed = false;
      this.batchStarted = false;
      try {
         sequence.accept(this);
      } catch (RuntimeException | Error failure) {
         if (this.batchStarted) AtlasTextRenderer.discardGlyphsAfterFailure(failure);
         if (this.posePushed) RenderFailureCleanup.suppress(failure, this.poses::popPose);
         throw failure;
      }
      if (this.posePushed) this.poses.popPose();
      return (int)(this.cursorX / 4.0F);
   }
}
