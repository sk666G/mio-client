package dev.schizo.client.profiling;

/** Shared frame-duration statistics. Percentiles use the exact nearest-rank definition. */
public final class FrameStatistics {
   public static final long HITCH_THRESHOLD_NANOS = 50_000_000L;

   private FrameStatistics() {}

   /** Sorted, nonempty prefix; percentile expressed in thousandths (990 = P99). */
   public static long nearestRank(long[] sorted, int count, int permille) {
      if (count <= 0 || count > sorted.length || permille < 1 || permille > 1000) {
         throw new IllegalArgumentException("Invalid percentile or sample count");
      }
      int index = (int)(((long)count * permille + 999L) / 1000L) - 1;
      return sorted[index];
   }

   public static boolean isHitch(long durationNanos) {
      return durationNanos > HITCH_THRESHOLD_NANOS;
   }
}
