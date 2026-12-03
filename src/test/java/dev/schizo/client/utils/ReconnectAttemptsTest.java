package dev.schizo.client.utils;

import org.junit.jupiter.api.Test;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class ReconnectAttemptsTest {
   @Test
   void retryLimitSurvivesScreenReplacementAndResetsForAnotherServer() {
      var retries = new ReconnectAttempts();
      retries.select("first");
      assertTrue(retries.claim(2));
      retries.select("first");
      assertTrue(retries.claim(2));
      assertFalse(retries.claim(2));
      retries.select("second");
      assertTrue(retries.claim(2));
      retries.reset();
      assertTrue(retries.claim(1));
   }

   @Test
   void backoffNeverShortensTheConfiguredInterval() {
      var retries = new ReconnectAttempts();
      retries.select("server");
      for (int i = 0; i < 100; i++) {
         retries.claim(100);
         assertEquals(900.0, retries.delaySeconds(900, true));
      }
   }

   @Test
   void backoffIsBoundedAndCountdownHandlesNanoTimeWrap() {
      var retries = new ReconnectAttempts();
      assertEquals(5.0, retries.delaySeconds(5, true));
      for (int i = 0; i < 100; i++) retries.claim(100);
      assertEquals(60.0, retries.delaySeconds(5, true));
      assertEquals(5.0, retries.delaySeconds(5, false));
      long start = Long.MAX_VALUE - 500_000_000L;
      assertEquals(1.0F, MonotonicCountdown.remainingSeconds(start, start + 1_000_000_000L, 2));
   }
   @Test
   void shortLivedSessionsCannotReplenishTheRetryBudget() {
      var retries = new ReconnectAttempts();
      for (int attempt = 0; attempt < 3; attempt++) {
         retries.beginConnection("example.invalid:25565");
         assertTrue(retries.claim(3));
         Object session = new Object();
         long start = TimeUnit.MINUTES.toNanos(attempt);
         retries.observeJoined(session, start);
         retries.observeJoined(session, start + TimeUnit.SECONDS.toNanos(29));
         retries.endConnection();
      }
      retries.beginConnection("example.invalid:25565");
      assertFalse(retries.claim(3));
      assertTrue(retries.exhausted(3));
   }

   @Test
   void stableSessionResetsBudgetAtThirtySecondsAcrossNanoTimeWrap() {
      var retries = new ReconnectAttempts();
      retries.beginConnection("example.invalid");
      assertTrue(retries.claim(1));
      Object session = new Object();
      long start = Long.MAX_VALUE - TimeUnit.SECONDS.toNanos(2);
      retries.observeJoined(session, start);
      retries.observeJoined(session, start + TimeUnit.SECONDS.toNanos(30) - 1);
      assertTrue(retries.exhausted(1));
      retries.observeJoined(session, start + TimeUnit.SECONDS.toNanos(30));
      assertFalse(retries.exhausted(1));
      assertTrue(retries.claim(1));
   }

   @Test
   void sessionReplacementAndMissingSessionRestartStabilityClock() {
      var retries = new ReconnectAttempts();
      retries.beginConnection("example.invalid");
      assertTrue(retries.claim(1));
      Object first = new Object();
      Object second = new Object();
      retries.observeJoined(first, 0L);
      retries.observeJoined(second, TimeUnit.SECONDS.toNanos(31));
      assertTrue(retries.exhausted(1));
      retries.observeJoined(null, TimeUnit.SECONDS.toNanos(61));
      retries.observeJoined(second, TimeUnit.SECONDS.toNanos(62));
      assertTrue(retries.exhausted(1));
      retries.observeJoined(second, TimeUnit.SECONDS.toNanos(92));
      assertFalse(retries.exhausted(1));
   }

   @Test
   void acceptedSameEndpointConnectionInvalidatesOldStabilityClock() {
      var retries = new ReconnectAttempts();
      retries.beginConnection("example.invalid");
      assertTrue(retries.claim(1));
      Object session = new Object();
      retries.observeJoined(session, 0L);
      retries.beginConnection("example.invalid");
      retries.observeJoined(session, TimeUnit.SECONDS.toNanos(31));
      assertTrue(retries.exhausted(1));
      retries.beginConnection("other.invalid");
      assertFalse(retries.exhausted(1));
   }
}
