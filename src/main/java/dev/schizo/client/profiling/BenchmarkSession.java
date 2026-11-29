package dev.schizo.client.profiling;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable summary of a bounded frame capture; p99 is a frame-duration percentile. */
public record BenchmarkSession(long frames, double seconds, double meanMillis, double p99Millis,
                               double maxMillis, long hitches, List<Double> timeline) {
   public BenchmarkSession {
      if (frames <= 0 || frames > BenchmarkCapture.MAX_FRAMES || !Double.isFinite(seconds) || seconds <= 0 || seconds > 30.0
         || !Double.isFinite(meanMillis) || meanMillis <= 0 || !Double.isFinite(p99Millis) || p99Millis <= 0
         || !Double.isFinite(maxMillis) || maxMillis > 30_000.0 || maxMillis < p99Millis || maxMillis < meanMillis
         || hitches < 0 || hitches > frames || timeline == null || timeline.size() > 30 || timeline.isEmpty()) {
         throw new IllegalArgumentException("Invalid benchmark summary");
      }
      double derivedSeconds = frames * meanMillis / 1_000.0;
      if (Math.abs(seconds - derivedSeconds) > Math.max(0.000000000001, seconds * 0.000001)) {
         throw new IllegalArgumentException("Benchmark duration and mean do not agree with the frame count");
      }
      List<Double> copiedTimeline = new ArrayList<>(timeline);
      boolean hasMeasuredBucket = false;
      for (Double value : copiedTimeline) {
         if (value == null) continue;
         if (!Double.isFinite(value) || value < 0 || value > maxMillis + 0.000001) {
            throw new IllegalArgumentException("Invalid timeline");
         }
         hasMeasuredBucket = true;
      }
      if (!hasMeasuredBucket) {
         throw new IllegalArgumentException("Benchmark timeline contains no measured buckets");
      }
      timeline = Collections.unmodifiableList(copiedTimeline);
   }
   public double averageFps() { return 1000.0 / meanMillis; }
   public double p99DerivedFps() { return 1000.0 / p99Millis; }
}
