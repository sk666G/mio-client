package dev.schizo.client.render;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResourceRetirementTest {
   @Test void allDetachedResourcesAreRetiredEvenWhenOneFails() {
      var retired = new ArrayList<String>();
      var first = new IllegalStateException("first");
      var second = new AssertionError("second");
      Throwable failure = ResourceRetirement.retireAll(new String[]{"a", null, "b", "c"}, resource -> {
         retired.add(resource);
         if (resource.equals("a")) throw first;
         if (resource.equals("b")) throw second;
      });
      assertEquals(List.of("a", "b", "c"), retired);
      assertSame(first, failure);
      assertArrayEquals(new Throwable[]{second}, failure.getSuppressed());
      assertSame(first, assertThrows(IllegalStateException.class, () -> ResourceRetirement.rethrow(failure)));
   }

   @Test void detachedOrEmptyResourcesNeedNoCleanup() {
      assertNull(ResourceRetirement.retireAll((String[])null, value -> fail("unexpected cleanup")));
      assertNull(ResourceRetirement.retireAll(new String[]{null}, value -> fail("unexpected cleanup")));
      assertDoesNotThrow(() -> ResourceRetirement.rethrow(null));
   }

   @Test void repeatedFailureDoesNotSelfSuppress() {
      var failure = new AssertionError("same");
      Throwable result = ResourceRetirement.retireAll(new String[]{"a", "b"}, value -> { throw failure; });
      assertSame(failure, result);
      assertEquals(0, result.getSuppressed().length);
      assertSame(failure, assertThrows(AssertionError.class, () -> ResourceRetirement.rethrow(result)));
   }
}
