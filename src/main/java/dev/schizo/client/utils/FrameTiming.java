/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.utils;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.profiling.BenchmarkCapture;
import dev.schizo.client.profiling.FrameStatistics;

import java.util.Arrays;
import net.minecraft.util.Mth;

public final class FrameTiming implements ClientAccess {
   private static final long NANOS_PER_SECOND = 1_000_000_000L;
   private static final long NANOS_PER_BUCKET = 1_000_000L;
   private static final long LOW_FPS_REFRESH_NANOS = 250_000_000L;
   private static final long ONE_SECOND_NANOS = NANOS_PER_SECOND;
   private static final int WINDOW_BUCKETS = 1001;
   private static final int FRAME_SAMPLE_CAPACITY = 65536;
   private static final int POINT_ONE_PERCENT_MIN_SAMPLES = 10_000;

   private final long[] bucketIds = new long[WINDOW_BUCKETS];
   private final int[] bucketCounts = new int[WINDOW_BUCKETS];

   // A fixed-size ring keeps frame history bounded and allocation-free during rendering.
   private final long[] frameSampleTimesNanos = new long[FRAME_SAMPLE_CAPACITY];
   private final long[] frameDurationsNanos = new long[FRAME_SAMPLE_CAPACITY];
   private final long[] percentileScratch = new long[FRAME_SAMPLE_CAPACITY];

   private long latestBucket = Long.MIN_VALUE;
   private int windowFrameCount;
   private long lastFrameTimeNanos;
   private long lastFrameRate;
   private long lastFrameDurationNanos;
   private long frameSequence;
   private boolean hasPreviousFrame;

   private int oldestFrameSampleIndex;
   private int frameSampleCount;
   private long totalFrameDurationNanos;
   private double totalSquaredFrameDurationNanos;
   private int stuttersInWindow;

   private long lastLowFpsUpdateNanos = Long.MIN_VALUE;
   private long cachedP50Nanos, cachedP95Nanos, cachedP99Nanos;
   private float cachedOnePercentLowFramesPerSecond;
   private float cachedOneTenthPercentLowFramesPerSecond;
   private boolean cachedPointOnePercentEligible;

   public int getFramesPerSecond() {
      return this.framesPerSecond;
   }

   private int framesPerSecond;

   /** Returns the number of rendered frames recorded since this tracker was created. */
   public long getFrameSequence() {
      return this.frameSequence;
   }

   /** Returns the most recent frame duration in milliseconds, or zero before two frames. */
   public float getFrameTimeMillis() {
      return this.lastFrameDurationNanos / 1_000_000.0F;
   }

   /** Returns the average frame duration in the rolling one-second history window. */
   public float getAverageFrameTimeMillis() {
      if (this.frameSampleCount == 0) {
         return 0.0F;
      }

      return this.totalFrameDurationNanos / (float)this.frameSampleCount / 1_000_000.0F;
   }

   /** Returns the number of frames slower than 50 ms in the rolling one-second window. */
   public int getStuttersPerSecond() {
      return this.stuttersInWindow;
   }

   /** Returns FPS derived from the 99th-percentile frame duration in the rolling window. */
   public float getOnePercentLowFramesPerSecond() {
      return this.getOnePercentLowFramesPerSecondAt(System.nanoTime());
   }

   public float getOneTenthPercentLowFramesPerSecond() {
      return this.getOneTenthPercentLowFramesPerSecondAt(System.nanoTime());
   }

   /** Returns the harmonic average FPS across frame intervals retained in the rolling one-second window. */
   public float getAverageFramesPerSecond() {
      return this.totalFrameDurationNanos == 0L
         ? 0.0F
         : (float)(this.frameSampleCount * (double)NANOS_PER_SECOND / this.totalFrameDurationNanos);
   }

   /** Population variance of retained frame intervals, in milliseconds squared. */
   public float getFrameTimeVarianceMillisSquared() {
      if (this.frameSampleCount == 0) {
         return 0.0F;
      }
      double mean = this.totalFrameDurationNanos / (double)this.frameSampleCount;
      double varianceNanosSquared = this.totalSquaredFrameDurationNanos / this.frameSampleCount - mean * mean;
      return (float)(Math.max(0.0D, varianceNanosSquared) / 1_000_000_000_000.0D);
   }

   /** True when the latest recorded frame exceeded the existing 50 ms hitch threshold. */
   public boolean isLastFrameLong() {
      return FrameStatistics.isHitch(this.lastFrameDurationNanos);
   }

   /**
    * Returns a chronological copy of the most recent frame intervals in milliseconds.
    * The internal rolling history remains private and is not exposed to render consumers.
    */
   public float[] getRecentFrameTimesMillis(int maximumSamples) {
      if (maximumSamples <= 0 || this.frameSampleCount == 0) {
         return new float[0];
      }

      int sampleCount = Math.min(maximumSamples, this.frameSampleCount);
      int firstSampleIndex = Math.floorMod(
         this.oldestFrameSampleIndex + this.frameSampleCount - sampleCount,
         FRAME_SAMPLE_CAPACITY
      );
      float[] samples = new float[sampleCount];
      for (int index = 0; index < sampleCount; index++) {
         int sampleIndex = (firstSampleIndex + index) % FRAME_SAMPLE_CAPACITY;
         samples[index] = this.frameDurationsNanos[sampleIndex] / 1_000_000.0F;
      }
      return samples;
   }

   /** A single cached, coherent set of nearest-rank frame-duration percentiles. */
   public Percentiles getFrameTimePercentiles() {
      return this.getFrameTimePercentilesAt(System.nanoTime());
   }

   Percentiles getFrameTimePercentilesAt(long currentTimeNanos) {
      this.refreshPercentiles(currentTimeNanos);
      return new Percentiles(this.cachedP50Nanos / 1_000_000.0,
         this.cachedP95Nanos / 1_000_000.0, this.cachedP99Nanos / 1_000_000.0);
   }

   /** Milliseconds; zero means no valid interval was available at refresh. */
   public record Percentiles(double p50Millis, double p95Millis, double p99Millis) {}

   float getOnePercentLowFramesPerSecondAt(long currentTimeNanos) {
      this.refreshPercentiles(currentTimeNanos);
      return this.cachedOnePercentLowFramesPerSecond;
   }

   float getOneTenthPercentLowFramesPerSecondAt(long currentTimeNanos) {
      if (this.frameSampleCount < POINT_ONE_PERCENT_MIN_SAMPLES) {
         return 0.0F;
      }
      this.refreshPercentiles(currentTimeNanos);
      return this.cachedOneTenthPercentLowFramesPerSecond;
   }

   private void refreshPercentiles(long currentTimeNanos) {
      boolean pointOnePercentEligible = this.frameSampleCount >= POINT_ONE_PERCENT_MIN_SAMPLES;
      if (this.lastLowFpsUpdateNanos == Long.MIN_VALUE
         || pointOnePercentEligible != this.cachedPointOnePercentEligible
         || currentTimeNanos < this.lastLowFpsUpdateNanos
         || currentTimeNanos - this.lastLowFpsUpdateNanos >= LOW_FPS_REFRESH_NANOS) {
         if (this.frameSampleCount == 0) {
            this.cachedP50Nanos = this.cachedP95Nanos = this.cachedP99Nanos = 0L;
            this.cachedOnePercentLowFramesPerSecond = 0.0F;
            this.cachedOneTenthPercentLowFramesPerSecond = 0.0F;
         } else {
            int firstSpan = Math.min(this.frameSampleCount,
               FRAME_SAMPLE_CAPACITY - this.oldestFrameSampleIndex);
            System.arraycopy(this.frameDurationsNanos, this.oldestFrameSampleIndex,
               this.percentileScratch, 0, firstSpan);
            int secondSpan = this.frameSampleCount - firstSpan;
            if (secondSpan > 0) {
               System.arraycopy(this.frameDurationsNanos, 0,
                  this.percentileScratch, firstSpan, secondSpan);
            }

            Arrays.sort(this.percentileScratch, 0, this.frameSampleCount);
            this.cachedP50Nanos = FrameStatistics.nearestRank(this.percentileScratch, this.frameSampleCount, 500);
            this.cachedP95Nanos = FrameStatistics.nearestRank(this.percentileScratch, this.frameSampleCount, 950);
            this.cachedP99Nanos = FrameStatistics.nearestRank(this.percentileScratch, this.frameSampleCount, 990);
            this.cachedOnePercentLowFramesPerSecond = (float)(NANOS_PER_SECOND / (double)this.cachedP99Nanos);
            if (this.frameSampleCount < POINT_ONE_PERCENT_MIN_SAMPLES) {
               this.cachedOneTenthPercentLowFramesPerSecond = 0.0F;
            } else {
               long oneTenthPercentFrameTime = FrameStatistics.nearestRank(
                  this.percentileScratch, this.frameSampleCount, 999);
               this.cachedOneTenthPercentLowFramesPerSecond =
                  (float)(NANOS_PER_SECOND / (double)oneTenthPercentFrameTime);
            }
         }

         this.cachedPointOnePercentEligible = pointOnePercentEligible;
         this.lastLowFpsUpdateNanos = currentTimeNanos;
      }

   }

   public float getFrameFactor(float rateScale) {
      if (!Float.isFinite(rateScale) || rateScale <= 0.0F) {
         return 0.0F;
      }
      return Mth.clamp(1.0F / ((float)this.lastFrameRate * rateScale), 0.0F, 1.0F);
   }

   public void recordFrame() {
      this.recordFrameAt(System.nanoTime());
   }

   void recordFrameAt(long sampledTimeNanos) {
      BenchmarkCapture benchmark = BenchmarkCapture.GLOBAL;
      BenchmarkCapture.Epoch captureEpoch = benchmark.captureEpoch();
      boolean clockMovedBackwards = this.hasPreviousFrame && sampledTimeNanos < this.lastFrameTimeNanos;
      this.recordFpsBucket(sampledTimeNanos);

      if (clockMovedBackwards) {
         this.clearFrameSamples();
         this.lastFrameDurationNanos = 0L;
         this.lastFrameRate = 0L;
      } else if (this.hasPreviousFrame && sampledTimeNanos > this.lastFrameTimeNanos) {
         long elapsedNanos = sampledTimeNanos - this.lastFrameTimeNanos;
         this.lastFrameDurationNanos = elapsedNanos;
         this.lastFrameRate = NANOS_PER_SECOND / elapsedNanos;
         this.appendFrameSample(sampledTimeNanos, elapsedNanos);
         benchmark.onFrame(sampledTimeNanos, elapsedNanos, captureEpoch);
      } else if (!this.hasPreviousFrame) {
         this.lastFrameDurationNanos = 0L;
      }
      // Equal clock readings still count as rendered frames, but are not measurable intervals.

      this.lastFrameTimeNanos = sampledTimeNanos;
      this.hasPreviousFrame = true;
      this.frameSequence++;
   }

   private void recordFpsBucket(long sampledTimeNanos) {
      long bucket = Math.floorDiv(sampledTimeNanos, NANOS_PER_BUCKET);
      if (this.latestBucket == Long.MIN_VALUE || bucket < this.latestBucket
         || bucket - this.latestBucket >= WINDOW_BUCKETS) {
         Arrays.fill(this.bucketIds, Long.MIN_VALUE);
         Arrays.fill(this.bucketCounts, 0);
         this.windowFrameCount = 0;
      } else if (bucket > this.latestBucket) {
         long oldFirstBucket = this.latestBucket - WINDOW_BUCKETS + 1L;
         long newFirstBucket = bucket - WINDOW_BUCKETS + 1L;
         for (long expired = oldFirstBucket; expired < newFirstBucket; expired++) {
            int index = (int)Math.floorMod(expired, WINDOW_BUCKETS);
            if (this.bucketIds[index] == expired) {
               this.windowFrameCount -= this.bucketCounts[index];
               this.bucketCounts[index] = 0;
               this.bucketIds[index] = Long.MIN_VALUE;
            }
         }
      }

      int index = (int)Math.floorMod(bucket, WINDOW_BUCKETS);
      if (this.bucketIds[index] != bucket) {
         if (this.bucketIds[index] != Long.MIN_VALUE) {
            this.windowFrameCount -= this.bucketCounts[index];
         }
         this.bucketIds[index] = bucket;
         this.bucketCounts[index] = 0;
      }
      this.bucketCounts[index]++;
      this.windowFrameCount++;
      this.latestBucket = bucket;
      this.framesPerSecond = this.windowFrameCount;
   }

   private void appendFrameSample(long sampledTimeNanos, long frameDurationNanos) {
      if (this.frameSampleCount == FRAME_SAMPLE_CAPACITY) {
         this.removeOldestFrameSample();
      }

      // Evict expired durations before adding: a long idle interval must not be summed with expired history.
      while (this.frameSampleCount > 0
         && sampledTimeNanos - this.frameSampleTimesNanos[this.oldestFrameSampleIndex] > ONE_SECOND_NANOS) {
         this.removeOldestFrameSample();
      }
      int writeIndex = (this.oldestFrameSampleIndex + this.frameSampleCount) % FRAME_SAMPLE_CAPACITY;
      this.frameSampleTimesNanos[writeIndex] = sampledTimeNanos;
      this.frameDurationsNanos[writeIndex] = frameDurationNanos;
      this.frameSampleCount++;
      this.totalFrameDurationNanos += frameDurationNanos;
      this.totalSquaredFrameDurationNanos += (double)frameDurationNanos * frameDurationNanos;
      if (FrameStatistics.isHitch(frameDurationNanos)) {
         this.stuttersInWindow++;
      }

   }

   private void removeOldestFrameSample() {
      long expiredDuration = this.frameDurationsNanos[this.oldestFrameSampleIndex];
      this.totalFrameDurationNanos -= expiredDuration;
      this.totalSquaredFrameDurationNanos -= (double)expiredDuration * expiredDuration;
      if (FrameStatistics.isHitch(expiredDuration)) {
         this.stuttersInWindow--;
      }
      this.oldestFrameSampleIndex = (this.oldestFrameSampleIndex + 1) % FRAME_SAMPLE_CAPACITY;
      this.frameSampleCount--;
      if(this.frameSampleCount==0) {
         this.totalFrameDurationNanos=0;
         this.totalSquaredFrameDurationNanos=0;
         this.stuttersInWindow=0;
         this.lastLowFpsUpdateNanos=Long.MIN_VALUE;
      } else if (expiredDuration > ONE_SECOND_NANOS) {
         // A long pause can dwarf the squared durations of normal frames. Recover their
         // contribution after subtracting that outlier rather than retaining cancellation error.
         double squared = 0.0;
         for (int i = 0; i < this.frameSampleCount; i++) {
            long duration = this.frameDurationsNanos[(this.oldestFrameSampleIndex + i) % FRAME_SAMPLE_CAPACITY];
            squared += (double)duration * duration;
         }
         this.totalSquaredFrameDurationNanos = squared;
      }
   }

   private void clearFrameSamples() {
      this.oldestFrameSampleIndex = 0;
      this.frameSampleCount = 0;
      this.totalFrameDurationNanos = 0L;
      this.totalSquaredFrameDurationNanos = 0.0D;
      this.stuttersInWindow = 0;
      this.lastLowFpsUpdateNanos = Long.MIN_VALUE;
      this.cachedP50Nanos = this.cachedP95Nanos = this.cachedP99Nanos = 0L;
      this.cachedOnePercentLowFramesPerSecond = 0.0F;
      this.cachedOneTenthPercentLowFramesPerSecond = 0.0F;
      this.cachedPointOnePercentEligible = false;
   }

   public FrameTiming() {
      Arrays.fill(this.bucketIds, Long.MIN_VALUE);
      this.lastFrameTimeNanos = System.nanoTime();
   }
}
