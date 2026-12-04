package dev.schizo.client.profiling;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;

/** JVM heap and cumulative GC counters, not native/GPU memory or measured pause duration. */
public record JvmMemorySnapshot(long usedBytes, long maximumBytes, long collections, long collectionMillis) {
   public static JvmMemorySnapshot capture() {
      var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
      return fromCounters(heap.getUsed(), heap.getMax(), ManagementFactory.getGarbageCollectorMXBeans());
   }

   /** An incomplete aggregate is unknown, not a deceptively low total. */
   static JvmMemorySnapshot fromCounters(long used, long maximum, List<GarbageCollectorMXBean> beans) {
      long count = 0, millis = 0;
      boolean countSupported = !beans.isEmpty(), timeSupported = !beans.isEmpty();
      for (var bean : beans) {
         long n = bean.getCollectionCount();
         long ms = bean.getCollectionTime();
         if (n >= 0) count += n; else countSupported = false;
         if (ms >= 0) millis += ms; else timeSupported = false;
      }
      return new JvmMemorySnapshot(used, maximum >= 0 ? maximum : Runtime.getRuntime().maxMemory(),
         countSupported ? count : -1, timeSupported ? millis : -1);
   }
}
