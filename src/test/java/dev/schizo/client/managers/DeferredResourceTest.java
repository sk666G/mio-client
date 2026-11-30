package dev.schizo.client.managers;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeferredResourceTest {
   @Test void constructionIsLazyAndSuccessfulIdentityIsStable() {
      var calls = new AtomicInteger();
      Object expected = new Object();
      var resource = new DeferredResource<>(() -> { calls.incrementAndGet(); return expected; });
      assertEquals(0, calls.get());
      assertSame(expected, resource.get());
      assertSame(expected, resource.get());
      assertEquals(1, calls.get());
   }

   @Test void failedConstructionCanRetryWithoutPublishingPartialResult() {
      var calls = new AtomicInteger();
      Object expected = new Object();
      var resource = new DeferredResource<>(() -> {
         if (calls.incrementAndGet() == 1) throw new IllegalStateException("allocation failed");
         return expected;
      });
      assertThrows(IllegalStateException.class, resource::get);
      assertSame(expected, resource.get());
      assertSame(expected, resource.get());
      assertEquals(2, calls.get());
   }

   @Test void nullResultDoesNotConsumeFactory() {
      var calls = new AtomicInteger();
      var resource = new DeferredResource<>(() -> calls.incrementAndGet() == 1 ? null : "ready");
      assertThrows(NullPointerException.class, resource::get);
      assertEquals("ready", resource.get());
   }

   @Test void recursionFailsAndDoesNotPoisonLaterAttempt() {
      var holder = new AtomicReference<DeferredResource<String>>();
      var calls = new AtomicInteger();
      holder.set(new DeferredResource<>(() -> calls.incrementAndGet() == 1 ? holder.get().get() : "ready"));
      assertThrows(IllegalStateException.class, holder.get()::get);
      assertEquals("ready", holder.get().get());
   }
}
