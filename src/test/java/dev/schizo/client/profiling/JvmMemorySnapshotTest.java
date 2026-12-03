package dev.schizo.client.profiling;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JvmMemorySnapshotTest {
   private static GarbageCollectorMXBean bean(long count, long millis) {
      return (GarbageCollectorMXBean) Proxy.newProxyInstance(
         JvmMemorySnapshotTest.class.getClassLoader(), new Class<?>[]{GarbageCollectorMXBean.class},
         (proxy, method, args) -> switch (method.getName()) {
            case "getCollectionCount" -> count;
            case "getCollectionTime" -> millis;
            default -> throw new UnsupportedOperationException(method.getName());
         });
   }

   @Test void aggregatesSupportedCounters() {
      var snapshot = JvmMemorySnapshot.fromCounters(20, 100, List.of(bean(2, 5), bean(3, 7)));
      assertEquals(new JvmMemorySnapshot(20, 100, 5, 12), snapshot);
   }

   @Test void partialSupportDoesNotMasqueradeAsCompleteTotals() {
      var snapshot = JvmMemorySnapshot.fromCounters(20, 100, List.of(bean(2, -1), bean(-1, 7)));
      assertEquals(-1, snapshot.collections());
      assertEquals(-1, snapshot.collectionMillis());
      var partial = JvmMemorySnapshot.fromCounters(20, 100, List.of(bean(2, -1), bean(3, 7)));
      assertEquals(5, partial.collections());
      assertEquals(-1, partial.collectionMillis());
      var empty = JvmMemorySnapshot.fromCounters(20, 100, List.of());
      assertEquals(-1, empty.collections());
      assertEquals(-1, empty.collectionMillis());
   }
}
