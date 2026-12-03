package dev.schizo.client.profiling;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BenchmarkCaptureTest {
   @Test void ignoresFrameTimestampFromBeforeCaptureStarted() {
      BenchmarkCapture capture = new BenchmarkCapture();
      capture.start(10_000_000L);
      capture.onFrame(9_000_000L, 1_000_000L);
      assertTrue(capture.isActive());
      capture.onFrame(20_000_000L, 10_000_000L);
      capture.onFrame(30_000_000L, 10_000_000L);
      assertEquals(1, capture.finish().frames());
   }

   @Test void capturesUniqueFramesAndSkipsBoundaryInterval() {
      BenchmarkCapture capture = new BenchmarkCapture();
      capture.start(0);
      capture.onFrame(10_000_000L, 10_000_000L);
      capture.onFrame(20_000_000L, 10_000_000L);
      capture.onFrame(80_000_000L, 60_000_000L);
      var result = capture.finish();
      assertEquals(2, result.frames());
      assertEquals(35.0, result.meanMillis(), 0.0001);
      assertEquals(60.0, result.p99Millis(), 0.0001);
      assertEquals(1, result.hitches());
      assertEquals(1, result.timeline().size());
      assertSame(result, capture.finish());
   }

   @Test void stopsAtDeadlineAndExcludesLateFrames() {
      BenchmarkCapture capture = new BenchmarkCapture();
      capture.start(0);
      capture.onFrame(10_000_000L, 10_000_000L);
      capture.onFrame(20_000_000L, 10_000_000L);
      capture.onFrame(BenchmarkCapture.DURATION_NANOS, 10_000_000L);
      assertFalse(capture.isActive());
      assertEquals(1, capture.finish().frames());
   }

   @Test void emptyAndInvalidIntervalsDoNotProduceSummary() {
      BenchmarkCapture capture = new BenchmarkCapture();
      capture.start(0);
      capture.onFrame(1, 1);
      capture.onFrame(2, 0);
      assertNull(capture.finish());
   }

   @Test void frameCapBoundsCaptureMemory() {
      BenchmarkCapture capture = new BenchmarkCapture();
      capture.start(0);
      for (int i = 1; i <= BenchmarkCapture.MAX_FRAMES + 2; i++) capture.onFrame(i * 100L, 100L);
      assertFalse(capture.isActive());
      assertEquals(BenchmarkCapture.MAX_FRAMES, capture.finish().frames());
   }

   @Test void ignoresDuplicateReorderedAndOverlappingIntervals() {
      var capture=new BenchmarkCapture();
      capture.start(0);
      capture.onFrame(10_000_000,10_000_000);
      capture.onFrame(20_000_000,10_000_000);
      capture.onFrame(20_000_000,10_000_000);
      capture.onFrame(19_000_000,1_000_000);
      capture.onFrame(30_000_000,20_000_000);
      capture.onFrame(40_000_000,10_000_000);
      var session=capture.finish();
      assertEquals(2,session.frames());
      assertEquals(0.020,session.seconds(),0.000001);
      assertEquals(10,session.meanMillis(),0.000001);
   }
   @Test void onlyCapturesWithValidSamplesAreSaveable() {
      var capture = new BenchmarkCapture();
      assertFalse(capture.hasSamples());
      capture.start(0);
      assertTrue(capture.hasCapture());
      assertFalse(capture.hasSamples());
      capture.onFrame(10, 10);
      capture.onFrame(20, 0);
      assertFalse(capture.hasSamples());
      capture.onFrame(30, 10);
      assertTrue(capture.hasSamples());
      BenchmarkSession completed = capture.finish();
      assertNotNull(completed);
      assertTrue(capture.hasSamples());
      assertFalse(capture.tryStart(100));
      assertTrue(capture.hasSamples());
      assertTrue(capture.markSaved(completed));
      assertFalse(capture.hasCapture());
      assertTrue(capture.tryStart(100));
      assertFalse(capture.hasSamples());
      assertNull(capture.finish());
      assertFalse(capture.hasSamples());
   }

   @Test void obsoleteAndForeignEpochsCannotAffectReplacementCapture() {
      var capture = new BenchmarkCapture();
      capture.start(0L);
      var obsolete = capture.captureEpoch();
      // Complete a real capture before exercising explicit retirement.
      capture.onFrame(10L, 10L, obsolete);
      capture.onFrame(20L, 10L, obsolete);
      BenchmarkSession previous = capture.finish();
      assertNotNull(previous);
      assertFalse(capture.tryStart(100L));
      assertTrue(capture.discardCompleted(previous));
      capture.start(100L);
      var current = capture.captureEpoch();
      var foreign = new BenchmarkCapture();
      foreign.start(100L);

      capture.onFrame(110L, 10L, current);
      capture.onFrame(120L, 10L, obsolete);
      capture.onFrame(125L, 5L, foreign.captureEpoch());
      capture.onFrame(130L, 20L, current);
      var session = capture.finish();
      assertEquals(1, session.frames());
      assertEquals(20.0 / 1_000_000.0, session.meanMillis(), 0.000000001);
   }

   @Test void obsoleteEpochCannotExpireReplacementCapture() {
      var capture = new BenchmarkCapture();
      capture.start(0L);
      var obsolete = capture.captureEpoch();
      capture.finish();
      capture.start(100L);
      capture.onFrame(100L + BenchmarkCapture.DURATION_NANOS, 10L, obsolete);
      assertTrue(capture.isActive());
      assertEquals(0, capture.frameCount());
   }

   @Test void sparseTimelineKeepsUnmeasuredSecondsAsGaps() {
      var capture = new BenchmarkCapture();
      capture.start(0L);
      capture.onFrame(10_000_000L, 10_000_000L);
      capture.onFrame(20_000_000L, 10_000_000L);
      capture.onFrame(2_010_000_000L, 10_000_000L);

      var session = capture.finish();
      assertEquals(2, session.frames());
      assertEquals(3, session.timeline().size());
      assertEquals(10.0, session.timeline().get(0), 0.000001);
      assertNull(session.timeline().get(1));
      assertEquals(10.0, session.timeline().get(2), 0.000001);
   }

   @Test void expiredEmptyCaptureHasNoSaveableSamples() {
      var capture = new BenchmarkCapture();
      capture.start(0);
      capture.onFrame(BenchmarkCapture.DURATION_NANOS, 10);
      assertFalse(capture.isActive());
      assertTrue(capture.hasCapture());
      assertFalse(capture.hasSamples());
      assertNull(capture.finish());
      assertFalse(capture.hasCapture());
   }

   @Test void nearestRankP99AndHitchBoundaryMatchLiveStatistics() {
      var capture = new BenchmarkCapture();
      capture.start(0L);
      long now = 1L;
      capture.onFrame(now, 1L);
      for (int i = 1; i <= 100; i++) {
         long duration = i == 100 ? 50_000_001L : i == 99 ? 50_000_000L : 10_000_000L;
         now += duration;
         capture.onFrame(now, duration);
      }
      var result = capture.finish();
      assertEquals(50.0, result.p99Millis());
      assertEquals(1, result.hitches());
   }
}
