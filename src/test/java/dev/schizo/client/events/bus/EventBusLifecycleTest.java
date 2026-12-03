package dev.schizo.client.events.bus;

import static org.junit.jupiter.api.Assertions.*;

import dev.schizo.client.events.EventHandler;
import dev.schizo.client.profiling.EventProfiler;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class EventBusLifecycleTest {
   @Test
   void concurrentSubscribeAndUnsubscribeKeepCacheAndDispatchInAgreement() throws Exception {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      CountingListener listener = new CountingListener();
      CyclicBarrier start = new CyclicBarrier(2);
      try (var workers = Executors.newFixedThreadPool(2)) {
         for (int i = 0; i < 500; i++) {
            var subscribe = workers.submit(() -> {
               start.await(5, TimeUnit.SECONDS);
               bus.subscribe(listener);
               return null;
            });
            var unsubscribe = workers.submit(() -> {
               start.await(5, TimeUnit.SECONDS);
               bus.unsubscribe(listener);
               return null;
            });
            subscribe.get(5, TimeUnit.SECONDS);
            unsubscribe.get(5, TimeUnit.SECONDS);
            assertEquals(bus.cachedSubscriberCount() == 1, bus.hasListeners(TickEvent.class));
            bus.unsubscribe(listener);
            assertFalse(bus.hasListeners(TickEvent.class));
         }
      }
   }

   @Test
   void subscribingTheSameObjectTwiceDoesNotDuplicateCallbacks() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      EventBus bus = new EventBus(profiler);
      CountingListener listener = new CountingListener();

      bus.subscribe(listener);
      bus.subscribe(listener);
      bus.post(new TickEvent());

      assertEquals(1, listener.calls.get());
      assertEquals(1, profiler.registeredCallbackCount());
   }

   @Test
   void unsubscribeOfNeverSubscribedObjectDoesNotRegisterProfilerCallbacks() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      EventBus bus = new EventBus(profiler);

      bus.unsubscribe(new CountingListener());

      assertEquals(0, profiler.registeredCallbackCount());
   }

   @Test
   void listenerCanBeUnsubscribedAndResubscribedExactlyOnce() {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      CountingListener listener = new CountingListener();

      bus.subscribe(listener);
      bus.unsubscribe(listener);
      bus.post(new TickEvent());
      assertEquals(0, listener.calls.get());

      bus.subscribe(listener);
      bus.post(new TickEvent());
      assertEquals(1, listener.calls.get());
   }

   @Test
   void unsubscribeReleasesSubscriberCacheAndResubscribeReusesProfilerHandle() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      EventBus bus = new EventBus(profiler);
      CountingListener listener = new CountingListener();

      bus.subscribe(listener);
      assertEquals(1, bus.cachedSubscriberCount());
      assertEquals(1, profiler.registeredCallbackCount());

      bus.unsubscribe(listener);
      assertEquals(0, bus.cachedSubscriberCount());

      bus.subscribe(listener);
      assertEquals(1, bus.cachedSubscriberCount());
      assertEquals(1, profiler.registeredCallbackCount());

      bus.post(new TickEvent());
      assertEquals(1, listener.calls.get());
   }

   @Test
   void directListenerSubscriptionIsAlsoIdempotent() {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      AtomicInteger calls = new AtomicInteger();
      EventListener listener = new EventListener() {
         @Override public boolean isStatic() { return false; }
         @Override public Class<?> getEventType() { return TickEvent.class; }
         @Override public int getPriority() { return 0; }
         @Override public void call(Object event) { calls.incrementAndGet(); }
      };

      bus.subscribeListener(listener);
      bus.subscribeListener(listener);
      bus.post(new TickEvent());

      assertEquals(1, calls.get());
      bus.unsubscribeListener(listener);
      bus.post(new TickEvent());
      assertEquals(1, calls.get());
   }



   @Test
   void inFlightDispatchSkipsListenerUnsubscribedAfterSnapshotCapture() throws Exception {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      java.util.concurrent.CountDownLatch firstListenerEntered = new java.util.concurrent.CountDownLatch(1);
      java.util.concurrent.CountDownLatch releaseFirstListener = new java.util.concurrent.CountDownLatch(1);
      AtomicInteger targetCalls = new AtomicInteger();
      EventListener blocker = directListener(100, event -> {
         firstListenerEntered.countDown();
         try {
            if (!releaseFirstListener.await(5, TimeUnit.SECONDS)) {
               throw new IllegalStateException("timed out waiting to release dispatch");
            }
         } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
         }
      });
      EventListener target = directListener(0, event -> targetCalls.incrementAndGet());
      bus.subscribeListener(blocker);
      bus.subscribeListener(target);

      try (var workers = Executors.newSingleThreadExecutor()) {
         var dispatch = workers.submit(() -> bus.post(new TickEvent()));
         assertTrue(firstListenerEntered.await(5, TimeUnit.SECONDS));
         bus.unsubscribeListener(target);
         releaseFirstListener.countDown();
         dispatch.get(5, TimeUnit.SECONDS);
      } finally {
         releaseFirstListener.countDown();
      }

      assertEquals(0, targetCalls.get());
   }

   @Test
   void oldDispatchCannotInvokeAListenerAfterItIsResubscribed() throws Exception {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      java.util.concurrent.CountDownLatch firstListenerEntered = new java.util.concurrent.CountDownLatch(1);
      java.util.concurrent.CountDownLatch releaseFirstListener = new java.util.concurrent.CountDownLatch(1);
      AtomicInteger targetCalls = new AtomicInteger();
      EventListener blocker = directListener(100, event -> {
         firstListenerEntered.countDown();
         try {
            if (!releaseFirstListener.await(5, TimeUnit.SECONDS)) {
               throw new IllegalStateException("timed out waiting to release dispatch");
            }
         } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
         }
      });
      EventListener target = directListener(0, event -> targetCalls.incrementAndGet());
      bus.subscribeListener(blocker);
      bus.subscribeListener(target);

      try (var workers = Executors.newSingleThreadExecutor()) {
         var dispatch = workers.submit(() -> bus.post(new TickEvent()));
         assertTrue(firstListenerEntered.await(5, TimeUnit.SECONDS));
         bus.unsubscribeListener(target);
         bus.subscribeListener(target);
         releaseFirstListener.countDown();
         dispatch.get(5, TimeUnit.SECONDS);
      } finally {
         releaseFirstListener.countDown();
      }

      assertEquals(0, targetCalls.get());
      bus.post(new TickEvent());
      assertEquals(1, targetCalls.get());
   }

   private static EventListener directListener(int priority, java.util.function.Consumer<Object> callback) {
      return new EventListener() {
         @Override public boolean isStatic() { return false; }
         @Override public Class<?> getEventType() { return TickEvent.class; }
         @Override public int getPriority() { return priority; }
         @Override public void call(Object event) { callback.accept(event); }
      };
   }

   @Test
   void cleanupDispatchRunsLaterListenersBeforeRethrowingRuntimeFailure() {
      EventFailureTracker failures = new EventFailureTracker(4);
      EventBus bus = new EventBus(new EventProfiler(() -> 0L), failures);
      FailingFirstListener first = new FailingFirstListener();
      CountingListener later = new CountingListener();

      bus.subscribe(first);
      bus.subscribe(later);

      IllegalStateException thrown = assertThrows(
         IllegalStateException.class,
         () -> bus.postCleanup(new TickEvent())
      );

      assertEquals("first failed", thrown.getMessage());
      assertEquals(1, later.calls.get());
      assertEquals(1L, failures.totalFailures());
   }

   @Test
   void listenerFailureAbortsLaterListenersForThatDispatch() {
      EventFailureTracker failures = new EventFailureTracker(4);
      EventBus bus = new EventBus(new EventProfiler(() -> 0L), failures);
      FailingFirstListener first = new FailingFirstListener();
      CountingListener later = new CountingListener();

      bus.subscribe(first);
      bus.subscribe(later);

      IllegalStateException thrown = assertThrows(
         IllegalStateException.class,
         () -> bus.post(new TickEvent())
      );

      assertEquals("first failed", thrown.getMessage());
      assertEquals(0, later.calls.get());
      assertEquals(1L, failures.totalFailures());
   }

   @Test
   void listenerFailuresAreAttributedAndStillPropagate() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      EventFailureTracker failures = new EventFailureTracker(4);
      EventBus bus = new EventBus(profiler, failures);
      FailingListener listener = new FailingListener();

      bus.subscribe(listener);
      IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> bus.post(new TickEvent()));

      assertEquals("boom", thrown.getMessage());
      assertEquals(1L, failures.totalFailures());
      EventFailureTracker.FailureSnapshot snapshot = failures.recentFailures().getFirst();
      assertTrue(snapshot.listener().contains("FailingListener"));
      assertEquals("TickEvent", snapshot.eventType());
      assertEquals("IllegalStateException", snapshot.failureType());
   }

   @Test
   void diagnosticFailureCannotMaskListenerFailure() {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L), new EventFailureTracker(4));
      IllegalStateException listenerFailure = new IllegalStateException("listener failed");
      IllegalArgumentException diagnosticFailure = new IllegalArgumentException("diagnostic failed");
      EventListener listener = new EventListener() {
         @Override public boolean isStatic() { return false; }
         @Override public Class<?> getEventType() { return TickEvent.class; }
         @Override public int getPriority() { return 0; }
         @Override public String diagnosticName() { throw diagnosticFailure; }
         @Override public void call(Object event) { throw listenerFailure; }
      };

      bus.subscribeListener(listener);
      RuntimeException thrown = assertThrows(RuntimeException.class, () -> bus.post(new TickEvent()));

      assertSame(listenerFailure, thrown);
      assertEquals(1, thrown.getSuppressed().length);
      assertSame(diagnosticFailure, thrown.getSuppressed()[0]);
   }

   @Test
   void concurrentStaticMutationsCannotLeaveHalfRegisteredSubscriber() throws Exception {
      EventBus bus = new EventBus(new EventProfiler(() -> 0L));
      CyclicBarrier start = new CyclicBarrier(2);
      try (var workers = Executors.newFixedThreadPool(2)) {
         for (int i = 0; i < 500; i++) {
            var subscribe = workers.submit(() -> {
               start.await(5, TimeUnit.SECONDS);
               bus.subscribeStatic(StaticListener.class);
               return null;
            });
            var unsubscribe = workers.submit(() -> {
               start.await(5, TimeUnit.SECONDS);
               bus.unsubscribeStatic(StaticListener.class);
               return null;
            });
            subscribe.get(5, TimeUnit.SECONDS);
            unsubscribe.get(5, TimeUnit.SECONDS);
            assertEquals(bus.hasListeners(TickEvent.class), bus.hasListeners(SecondEvent.class));
            bus.unsubscribeStatic(StaticListener.class);
            assertFalse(bus.hasListeners(TickEvent.class));
            assertFalse(bus.hasListeners(SecondEvent.class));
         }
      }
   }

   @Test
   void staticSubscriptionDoesNotConstructInstanceHandlerMetadata() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      EventBus bus = new EventBus(profiler);
      bus.subscribeStatic(MixedListener.class);
      assertEquals(1, profiler.registeredCallbackCount());
      assertTrue(bus.hasListeners(TickEvent.class));
      assertFalse(bus.hasListeners(SecondEvent.class));
      bus.unsubscribeStatic(MixedListener.class);
      assertFalse(bus.hasListeners(TickEvent.class));
   }

   @Test
   void failedListenerConstructionDoesNotRegisterProfilerMetadata() throws Exception {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      var method = MixedListener.class.getDeclaredMethod("instanceHandler", SecondEvent.class);
      assertThrows(IllegalStateException.class, () -> new MethodEventListener(
         MixedListener.class, new Object(), method, profiler, "MixedListener", null));
      assertEquals(0, profiler.registeredCallbackCount());
   }

   @Test
   void callbackStartedBeforeResetDoesNotEnterNewEpoch() {
      var clock = new java.util.concurrent.atomic.AtomicLong();
      EventProfiler profiler = new EventProfiler(clock::get);
      EventBus bus = new EventBus(profiler);
      var handle = profiler.registerCallback("Owner", "Module", "tick", "TickEvent");
      AtomicInteger calls = new AtomicInteger();
      bus.subscribeListener(new EventListener() {
         @Override public boolean isStatic() { return false; }
         @Override public Class<?> getEventType() { return TickEvent.class; }
         @Override public int getPriority() { return 0; }
         @Override public EventProfiler.CallbackHandle profileHandle() { return handle; }
         @Override public void call(Object event) {
            clock.addAndGet(10L);
            if (calls.incrementAndGet() == 1) profiler.reset();
            clock.addAndGet(20L);
         }
      });
      profiler.start();
      bus.post(new TickEvent());
      assertTrue(profiler.topCallbacks(10).isEmpty());
      assertTrue(profiler.topModules(10).isEmpty());
      bus.post(new TickEvent());
      assertEquals(2, calls.get());
      assertEquals(1L, profiler.topCallbacks(10).getFirst().invocationCount());
      assertEquals(30L, profiler.topCallbacks(10).getFirst().totalNanos());
      assertEquals(30L, profiler.topModules(10).getFirst().totalNanos());
   }

   @Test
   void guardedHudRecordingRejectsObsoleteAndForeignEpochs() {
      EventProfiler profiler = new EventProfiler(() -> 0L);
      var handle = profiler.registerHudWidget("Metrics");
      var previous = profiler.captureEpoch();
      profiler.reset();
      profiler.recordHudRender(handle, 100L, previous);
      profiler.recordHudRender(handle, 100L, new EventProfiler(() -> 0L).captureEpoch());
      assertTrue(profiler.topHudWidgets(10).isEmpty());
      profiler.recordHudRender(handle, 25L, profiler.captureEpoch());
      assertEquals(1L, profiler.topHudWidgets(10).getFirst().invocationCount());
      assertEquals(25L, profiler.topHudWidgets(10).getFirst().totalNanos());
   }

   private static final class MixedListener {
      @EventHandler private static void staticHandler(TickEvent event) {}
      @EventHandler private void instanceHandler(SecondEvent event) {}
   }

   private static final class SecondEvent {}

   private static final class StaticListener {
      @EventHandler private static void first(TickEvent event) {}
      @EventHandler private static void second(SecondEvent event) {}
   }

   private static final class TickEvent {
   }


   private static final class FailingFirstListener {
      @EventHandler(priority = 100)
      private void onTick(TickEvent event) {
         throw new IllegalStateException("first failed");
      }
   }

   private static final class FailingListener {
      @EventHandler
      private void onTick(TickEvent event) {
         throw new IllegalStateException("boom");
      }
   }

   private static final class CountingListener {
      private final AtomicInteger calls = new AtomicInteger();

      @EventHandler
      private void onTick(TickEvent event) {
         this.calls.incrementAndGet();
      }
   }
}
