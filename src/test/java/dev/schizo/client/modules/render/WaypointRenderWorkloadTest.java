package dev.schizo.client.modules.render;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class WaypointRenderWorkloadTest {
   private record Point(int id, double x, double y, double z) {
      double distanceSquared() {
         return x * x + y * y + z * z;
      }
   }

   @Test
   void deterministicDenseWorkloadEvaluatesKeysOnceAndPreservesLegacyOrder() {
      List<Point> input = new ArrayList<>();
      for (int i = 0; i < 4096; i++) {
         input.add(new Point(i, i % 64, 64, (i / 64) % 32));
      }
      Collections.shuffle(input, new Random(0x5C4120L));
      List<Point> legacy = new ArrayList<>(input);
      AtomicInteger legacyEvaluations = new AtomicInteger();
      legacy.sort(Comparator.comparingDouble(point -> {
         legacyEvaluations.incrementAndGet();
         return point.distanceSquared();
      }));
      AtomicInteger evaluations = new AtomicInteger();
      WaypointRenderWorkload.sortByKey(input, point -> {
         evaluations.incrementAndGet();
         return point.distanceSquared();
      });
      assertEquals(legacy, input);
      assertEquals(4096, evaluations.get());
      assertTrue(legacyEvaluations.get() > evaluations.get());
   }

   @Test
   void preservesStableTiesAndDoubleComparatorOrdering() {
      List<Double> values = new ArrayList<>(List.of(Double.NaN, 1.0, -0.0, 0.0, 1.0, Double.NEGATIVE_INFINITY));
      List<Double> expected = new ArrayList<>(values);
      expected.sort(Double::compare);
      WaypointRenderWorkload.sortByKey(values, Double::doubleValue);
      assertEquals(expected, values);
   }

   @Test
   void emptyAndSingletonNeedNoKeyEvaluation() {
      WaypointRenderWorkload.sortByKey(new ArrayList<Integer>(), ignored -> fail("Unexpected key evaluation"));
      WaypointRenderWorkload.sortByKey(new ArrayList<>(List.of(1)), ignored -> fail("Unexpected key evaluation"));
   }

   @Test
   void snapshotsAreImmutableAndRejectDifferentWorldIdentities() {
      Object firstWorld = new String("dimension");
      Object nextWorld = new String("dimension");
      List<String> source = new ArrayList<>(List.of("waypoint"));
      var snapshot = new WaypointRenderWorkload.Snapshot<>(firstWorld, source);
      source.clear();
      assertEquals(List.of("waypoint"), snapshot.entriesFor(firstWorld));
      assertTrue(snapshot.entriesFor(nextWorld).isEmpty());
      assertTrue(snapshot.entriesFor(null).isEmpty());
      assertFalse(WaypointRenderWorkload.Snapshot.empty().belongsTo(null));
      assertThrows(UnsupportedOperationException.class, () -> snapshot.entriesFor(firstWorld).clear());
   }
}
