package dev.schizo.client.utils.network;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BoundedWebhookResponseTest {
   @Test
   void exactByteLimitPreservesUtf8AcrossChunks() {
      var subscriber = new BoundedWebhookResponse(4);
      var subscription = new TestSubscription();
      subscriber.onSubscribe(subscription);
      byte[] bytes = "aéz".getBytes(StandardCharsets.UTF_8);
      subscriber.onNext(List.of(ByteBuffer.wrap(bytes, 0, 2)));
      subscriber.onNext(List.of(ByteBuffer.wrap(bytes, 2, 2)));
      subscriber.onComplete();
      assertEquals("aéz", subscriber.getBody().toCompletableFuture().join());
      assertFalse(subscription.cancelled);
   }

   @Test
   void oversizedChunkCancelsBeforeBufferingIt() {
      var subscriber = new BoundedWebhookResponse(4);
      var subscription = new TestSubscription();
      subscriber.onSubscribe(subscription);
      subscriber.onNext(List.of(ByteBuffer.wrap(new byte[3])));
      subscriber.onNext(List.of(ByteBuffer.wrap(new byte[1]), ByteBuffer.wrap(new byte[1])));
      subscriber.onComplete();
      assertTrue(subscription.cancelled);
      var failure = assertThrows(CompletionException.class, () -> subscriber.getBody().toCompletableFuture().join());
      assertInstanceOf(IOException.class, failure.getCause());
   }

   @Test
   void emptyBodyIsAccepted() {
      var subscriber = new BoundedWebhookResponse(0);
      subscriber.onSubscribe(new TestSubscription());
      subscriber.onComplete();
      assertEquals("", subscriber.getBody().toCompletableFuture().join());
   }

   private static final class TestSubscription implements Flow.Subscription {
      boolean cancelled;
      @Override public void request(long count) {}
      @Override public void cancel() { cancelled = true; }
   }
}
