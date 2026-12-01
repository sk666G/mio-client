/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.ClientContext;
import dev.schizo.client.render.ClientRenderTypes;
import dev.schizo.client.render.MeshBuffer;
import dev.schizo.client.render.MeshDrawContext;
import dev.schizo.client.render.ResizableHudWidgetRenderer;
import dev.schizo.client.render.VertexGeometry;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.utils.FrameTiming;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.awt.Color;
import java.util.Arrays;

public class FrameTimeGraphModule extends HudWidgetModule {
   private static final float DEFAULT_FRAME_TIME_MILLIS = 1000.0F / 60.0F;

   private final Setting<Float> ceilingSetting;
   private final Setting<Integer> heightSetting;
   private final Setting<Integer> widthSetting;
   private final Setting<Integer> targetFpsSetting;
   private final Setting<Boolean> averageSetting;
   private float[] frameTimeSamples;
   private int sampleCount;
   private int nextSampleIndex;
   private long lastFrameSequence = -1L;

   @Override
   public void onEnable() {
      this.ensureSampleCapacity(this.widthSetting.getValue());

      FrameTiming frameTiming = ClientContext.frameTiming;
      float initialFrameTime = frameTiming.getFrameTimeMillis();
      if (!Float.isFinite(initialFrameTime) || !(initialFrameTime > 0.0F)) {
         initialFrameTime = DEFAULT_FRAME_TIME_MILLIS;
      }

      Arrays.fill(this.frameTimeSamples, initialFrameTime);
      this.sampleCount = this.frameTimeSamples.length;
      this.nextSampleIndex = 0;
      this.lastFrameSequence = frameTiming.getFrameSequence();
   }

   @Override
   public float[] calculateDimensions() {
      return this.dimensions(this.widthSetting.getValue(), this.heightSetting.getValue());
   }

   @Override
   public void renderContent(PoseStack poses) {
      int width = this.widthSetting.getValue();
      int height = this.heightSetting.getValue();
      float ceiling = this.ceilingSetting.getValue();
      this.ensureSampleCapacity(width);

      FrameTiming frameTiming = ClientContext.frameTiming;
      long currentFrameSequence = frameTiming.getFrameSequence();
      if (currentFrameSequence != this.lastFrameSequence) {
         this.appendSample(frameTiming.getFrameTimeMillis());
         this.lastFrameSequence = currentFrameSequence;
      }

      if (this.sampleCount < 2) {
         return;
      }

      MeshBuffer buffer = MeshDrawContext.getBuffer();
      buffer.begin(Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH);

      Color graphBaseColor = this.getHudColor(
         this.getRenderer().getY() + height / 2.0F
      );
      int rgb = graphBaseColor.getRGB() & 0x00FFFFFF;
      int graphColor = rgb | 0xFF000000;
      int guideColor = rgb | (72 << 24);

      // A subtle 16.67 ms guide makes the 60 FPS frame budget easy to read.
      float sixtyFpsY = FrameTimeGraphGeometry.sampleY(DEFAULT_FRAME_TIME_MILLIS, height, ceiling);
      VertexGeometry.appendLine(
         buffer, poses.last(), 0.0F, sixtyFpsY, 0.0F,
         width - 1.0F, sixtyFpsY, 0.0F, 1.0F, guideColor
      );

      int targetFps = this.targetFpsSetting.getValue();
      if (targetFps != 60) {
         float targetFrameTime = 1000.0F / targetFps;
         float targetY = FrameTimeGraphGeometry.sampleY(targetFrameTime, height, ceiling);
         int targetColor = (graphColor & 0x00FFFFFF) | (140 << 24);
         VertexGeometry.appendLine(
            buffer, poses.last(), 0.0F, targetY, 0.0F,
            width - 1.0F, targetY, 0.0F, 1.0F, targetColor
         );
      }

      if (this.averageSetting.getValue()) {
         float averageY = FrameTimeGraphGeometry.sampleY(frameTiming.getAverageFrameTimeMillis(), height, ceiling);
         int averageColor = (graphColor & 0x00FFFFFF) | (210 << 24);
         VertexGeometry.appendLine(
            buffer, poses.last(), 0.0F, averageY, 0.0F,
            width - 1.0F, averageY, 0.0F, 1.0F, averageColor
         );
      }

      int capacity = this.frameTimeSamples.length;
      int firstX = FrameTimeGraphGeometry.firstSampleX(width, this.sampleCount);
      int cursor = Math.floorMod(this.nextSampleIndex - this.sampleCount, capacity);
      float previousY = FrameTimeGraphGeometry.sampleY(this.frameTimeSamples[cursor], height, ceiling);
      for (int sampleIndex = 1; sampleIndex < this.sampleCount; sampleIndex++) {
         cursor = FrameTimeGraphGeometry.nextIndex(cursor, capacity);
         float currentY = FrameTimeGraphGeometry.sampleY(this.frameTimeSamples[cursor], height, ceiling);
         VertexGeometry.appendLine(
            buffer, poses.last(), firstX + sampleIndex - 1, previousY, 0.0F, firstX + sampleIndex, currentY, 0.0F,
            1.0F, graphColor
         );
         previousY = currentY;
      }
      buffer.draw(ClientRenderTypes.worldLines());
   }

   private void appendSample(float frameTimeMillis) {
      this.frameTimeSamples[this.nextSampleIndex] = Float.isFinite(frameTimeMillis) ? Math.max(0F, frameTimeMillis) : DEFAULT_FRAME_TIME_MILLIS;
      this.nextSampleIndex = (this.nextSampleIndex + 1) % this.frameTimeSamples.length;
      if (this.sampleCount < this.frameTimeSamples.length) {
         this.sampleCount++;
      }
   }

   private void ensureSampleCapacity(int capacity) {
      int requestedCapacity = Math.max(2, capacity);
      if (this.frameTimeSamples != null && this.frameTimeSamples.length == requestedCapacity) {
         return;
      }

      float[] resizedSamples = new float[requestedCapacity];
      if (this.frameTimeSamples != null && this.sampleCount > 0) {
         int retainedSamples = Math.min(this.sampleCount, requestedCapacity);
         int oldestSampleIndex = Math.floorMod(this.nextSampleIndex - this.sampleCount, this.frameTimeSamples.length);
         int firstRetainedIndex = this.sampleCount - retainedSamples;
         for (int index = 0; index < retainedSamples; index++) {
            resizedSamples[index] = this.frameTimeSamples[
               (oldestSampleIndex + firstRetainedIndex + index) % this.frameTimeSamples.length
            ];
         }
         this.sampleCount = retainedSamples;
         this.nextSampleIndex = retainedSamples % requestedCapacity;
      } else {
         this.sampleCount = 0;
         this.nextSampleIndex = 0;
      }

      this.frameTimeSamples = resizedSamples;
   }

   public FrameTimeGraphModule() {
      super("Frame Time Graph", new String[]{"frametimegraph", "ftgraph"});

      this.ceilingSetting = this.add(new NumberSetting<>(
         "MaxFrameTime",
         50.0F,
         16.0F,
         100.0F
      ));
      this.heightSetting = this.add(new NumberSetting<>(
         "Height",
         32,
         10,
         80
      ));
      this.widthSetting = this.add(new NumberSetting<>(
         "Width",
         100,
         50,
         200
      ));
      this.targetFpsSetting = this.add(new NumberSetting<>(
         "TargetFPS",
         60,
         30,
         240
      ));
      this.averageSetting = this.add(new BooleanSetting("AverageLine", false));
      this.frameTimeSamples = new float[this.widthSetting.getValue()];
      this.setRenderer(new ResizableHudWidgetRenderer(this));
   }
}
