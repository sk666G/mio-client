package dev.schizo.client.utils;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReconnectTargetTest {
   @Test
   void staleOrInactiveScreenCannotClaimRetryBudget() {
      Object server = new Object();
      var target = new ReconnectTarget<>(server, "example.invalid:25566");
      var claims = new AtomicInteger();
      var permit = (java.util.function.BooleanSupplier) () -> {
         claims.incrementAndGet();
         return true;
      };
      assertFalse(target.tryStart(false, server, target.address(), permit));
      assertFalse(target.tryStart(true, new Object(), target.address(), permit));
      assertFalse(target.tryStart(true, server, "example.invalid:25567", permit));
      assertEquals(0, claims.get());
      assertTrue(target.tryStart(true, server, target.address(), permit));
      assertFalse(target.tryStart(true, server, target.address(), permit));
      assertEquals(1, claims.get());
   }

   @Test
   void rejectedAutomaticAttemptDoesNotBlockExplicitManualAttempt() {
      Object server = new Object();
      var target = new ReconnectTarget<>(server, "example.invalid");
      assertFalse(target.tryStart(true, server, target.address(), () -> false));
      assertTrue(target.tryStart(true, server, target.address(), () -> true));
      assertFalse(target.tryStart(true, server, target.address(), () -> true));
   }

   @Test
   void automaticRetriesStayBoundedAcrossFailedConnectionsAndServerSwitches() {
      Object server = new Object();
      var retries = new ReconnectAttempts();
      retries.select("example.invalid:25566");
      for (int i = 0; i < 2; i++) {
         var screen = new ReconnectTarget<>(server, "example.invalid:25566");
         assertTrue(screen.tryStart(true, server, screen.address(), () -> retries.claim(2)));
         assertFalse(screen.tryStart(true, server, screen.address(), () -> retries.claim(2)));
         retries.select(screen.address());
      }
      var exhausted = new ReconnectTarget<>(server, "example.invalid:25566");
      assertFalse(exhausted.tryStart(true, server, exhausted.address(), () -> retries.claim(2)));
      Object other = new Object();
      retries.select("other.invalid:25567");
      var replacement = new ReconnectTarget<>(other, "other.invalid:25567");
      assertTrue(replacement.tryStart(true, other, replacement.address(), () -> retries.claim(2)));
      assertFalse(exhausted.tryStart(true, other, replacement.address(), () -> retries.claim(2)));
   }

   @Test
   void missingOrBlankTargetCannotLaunch() {
      Object server = new Object();
      assertFalse(new ReconnectTarget<>(null, null).canStart(true, null, null));
      assertFalse(new ReconnectTarget<>(server, null).canStart(true, server, null));
      assertFalse(new ReconnectTarget<>(server, " ").canStart(true, server, " "));
   }

   @Test
   void fallbackServerDataPreservesPortAndIpv6Brackets() {
      assertEquals("example.invalid:25566", ReconnectTarget.formatAddress("example.invalid", 25566));
      assertEquals("[2001:db8::1]:25566", ReconnectTarget.formatAddress("2001:db8::1", 25566));
      assertEquals("[::1]:25565", ReconnectTarget.formatAddress("[::1]", 25565));
   }
}
