package dev.schizo.client.profiling;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FrameStatisticsTest {
   @Test void nearestRankUsesOnlySortedPrefixAndExactIntegerRanks() {
      long[] values = new long[1001];
      for (int i = 0; i < 1000; i++) values[i] = i + 1;
      assertEquals(500L, FrameStatistics.nearestRank(values, 1000, 500));
      assertEquals(950L, FrameStatistics.nearestRank(values, 1000, 950));
      assertEquals(990L, FrameStatistics.nearestRank(values, 1000, 990));
      assertEquals(999L, FrameStatistics.nearestRank(values, 1000, 999));
      assertEquals(1L, FrameStatistics.nearestRank(values, 1, 999));
      assertThrows(IllegalArgumentException.class, () -> FrameStatistics.nearestRank(values, 0, 990));
      assertThrows(IllegalArgumentException.class, () -> FrameStatistics.nearestRank(values, 1000, 1001));
   }
}
