import dev.schizo.client.profiling.BenchmarkCapture;
import dev.schizo.client.profiling.FrameStatistics;
import java.util.Arrays;

/** Standalone component microbenchmark; no Minecraft dependencies or timing assertions. */
public final class OracleDiagnosticsBenchmark {
   private static final int OPS = 100_000;
   private static final int ROUNDS = 9;
   private static volatile long sink;

   private static double capture(boolean active) {
      BenchmarkCapture capture = new BenchmarkCapture();
      if (active) capture.start(0L);
      long now = 0L;
      long begin = System.nanoTime();
      for (int i = 0; i < OPS; i++) {
         now += 100_000L;
         var epoch = capture.captureEpoch();
         capture.onFrame(now, 100_000L, epoch);
      }
      long elapsed = System.nanoTime() - begin;
      if (capture.frameCount() != (active ? OPS - 1 : 0)) throw new AssertionError("Unexpected count");
      sink = capture.frameCount();
      return elapsed / (double) OPS;
   }

   private static double rank(int size) {
      long[] sorted = new long[size];
      for (int i = 0; i < size; i++) sorted[i] = i + 1;
      long sum = 0L;
      long start = System.nanoTime();
      for (int i = 0; i < OPS; i++) {
         int count = size - (i & 15);
         sum += FrameStatistics.nearestRank(sorted, count, 500);
         sum += FrameStatistics.nearestRank(sorted, count, 950);
         sum += FrameStatistics.nearestRank(sorted, count, 990);
      }
      long elapsed = System.nanoTime() - start;
      sink = sum;
      return elapsed / (double) OPS;
   }

   private static void report(String label, double[] times) {
      Arrays.sort(times);
      System.out.printf(java.util.Locale.ROOT, "%s: min %.2f, median %.2f, max %.2f ns/op%n",
         label, times[0], times[times.length / 2], times[times.length - 1]);
   }

   public static void main(String[] args) {
      System.out.println(System.getProperty("java.runtime.version") + " / " + System.getProperty("os.arch"));
      for (int i = 0; i < 10; i++) { capture(false); capture(true); rank(65536); }
      double[] idle = new double[ROUNDS], active = new double[ROUNDS], ranks = new double[ROUNDS];
      for (int i = 0; i < ROUNDS; i++) {
         if ((i & 1) == 0) { idle[i] = capture(false); active[i] = capture(true); }
         else { active[i] = capture(true); idle[i] = capture(false); }
         ranks[i] = rank(65536);
      }
      report("Idle capture call", idle);
      report("Active capture call", active);
      report("Three ranks on sorted array (excludes sort/copy)", ranks);
   }
}
