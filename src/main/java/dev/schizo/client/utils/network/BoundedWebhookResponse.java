package dev.schizo.client.utils.network;

import java.io.IOException;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Caps actual received bytes, including chunked responses with no Content-Length. */
public final class BoundedWebhookResponse implements BodySubscriber<String> {
   public static final int MAX_BYTES = 64 * 1024;
   private final BodySubscriber<String> delegate = BodySubscribers.ofString(StandardCharsets.UTF_8);
   private final int maximumBytes;
   private int received;
   private Flow.Subscription subscription;
   private boolean done;

   public BoundedWebhookResponse(int maximumBytes) {
      if (maximumBytes < 0) throw new IllegalArgumentException("Negative response limit");
      this.maximumBytes = maximumBytes;
   }

   @Override
   public CompletionStage<String> getBody() {
      return delegate.getBody();
   }

   @Override
   public void onSubscribe(Flow.Subscription subscription) {
      this.subscription = subscription;
      delegate.onSubscribe(subscription);
   }

   @Override
   public void onNext(List<ByteBuffer> buffers) {
      if (done) return;
      for (ByteBuffer buffer : buffers) {
         if (buffer.remaining() > maximumBytes - received) {
            done = true;
            subscription.cancel();
            delegate.onError(new IOException("Webhook response exceeds supported size"));
            return;
         }
         received += buffer.remaining();
      }
      delegate.onNext(buffers);
   }

   @Override
   public void onError(Throwable error) {
      if (!done) {
         done = true;
         delegate.onError(error);
      }
   }

   @Override
   public void onComplete() {
      if (!done) {
         done = true;
         delegate.onComplete();
      }
   }
}
