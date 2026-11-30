package dev.schizo.client.modules.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class HudNotificationTest {
   private static final long MILLIS = 1_000_000L;

   @Test
   void transitionsRespectShortLifetimesAndExpiry() {
      assertEquals(0F, HudNotification.transitionProgress(0, 100, 250, 0F, false));
      assertEquals(0.2F, HudNotification.transitionProgress(50, 100, 250, 0F, false), 0.0001F);
      assertEquals(0.04F, HudNotification.transitionProgress(90, 100, 250, 0F, false), 0.0001F);
      assertEquals(0F, HudNotification.transitionProgress(100, 100, 250, 0F, false));
      assertEquals(1F, HudNotification.transitionProgress(500, 3000, 250, 0F, false));
      assertEquals(0.5F, HudNotification.transitionProgress(2875, 3000, 250, 0F, false));
      assertEquals(0.25F, HudNotification.transitionProgress(125, 3000, 250, 0.25F, false));
   }

   @Test
   void reducedMotionSkipsEntryAndExitWhilePreservingVisibilityBudget() {
      assertEquals(1F, HudNotification.transitionProgress(0, 100, 250, 0F, true));
      assertEquals(0.5F, HudNotification.transitionProgress(99, 100, 250, 0.5F, true));
      assertEquals(0F, HudNotification.transitionProgress(100, 100, 250, 0F, true));
      assertEquals(0F, HudNotification.transitionProgress(0, 0, 250, 0F, true));
      assertEquals(0F, HudNotification.transitionProgress(-1, 100, 250, 0F, false));
      assertEquals(0F, HudNotification.transitionProgress(10, 100, 250, Float.NaN, false));
      assertEquals(1F, HudNotification.transitionProgress(1, 100, 0, 0F, false));
   }

   @Test
   void tracksLifetimeAndExpiryWithMonotonicTime() {
      AtomicLong clock = new AtomicLong(1_000_000_000L);
      HudNotification notification = new HudNotification("test", 1_000L, null, clock::get);

      assertEquals(0L, notification.getElapsedMillis());
      assertEquals(1_000L, notification.getLifetimeMillis());
      assertFalse(notification.isExpired());

      clock.addAndGet(999L * MILLIS);
      assertEquals(999L, notification.getElapsedMillis());
      assertFalse(notification.isExpired());

      clock.addAndGet(1L * MILLIS);
      assertTrue(notification.isExpired());
   }

   @Test
   void finishAfterShortensTheDeadlineWithoutRestartingElapsedTime() {
      AtomicLong clock = new AtomicLong(0L);
      HudNotification notification = new HudNotification("test", 10_000L, null, clock::get);

      clock.addAndGet(1_000L * MILLIS);
      notification.finishAfter(500L);

      assertEquals(1_000L, notification.getElapsedMillis());
      assertEquals(1_500L, notification.getLifetimeMillis());

      clock.addAndGet(499L * MILLIS);
      assertFalse(notification.isExpired());
      clock.addAndGet(1L * MILLIS);
      assertTrue(notification.isExpired());
   }

   @Test
   void expirySurvivesSignedLongWraparound() {
      AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 50L * MILLIS);
      HudNotification notification = new HudNotification("test", 100L, null, clock::get);

      clock.addAndGet(50L * MILLIS);
      assertEquals(50L, notification.getElapsedMillis());
      assertFalse(notification.isExpired());

      clock.addAndGet(50L * MILLIS);
      assertEquals(100L, notification.getElapsedMillis());
      assertTrue(notification.isExpired());
   }

   @Test
   void negativeDurationsExpireImmediately() {
      AtomicLong clock = new AtomicLong(123L);
      HudNotification notification = new HudNotification("test", -1L, null, clock::get);

      assertEquals(0L, notification.getLifetimeMillis());
      assertTrue(notification.isExpired());
   }
}
