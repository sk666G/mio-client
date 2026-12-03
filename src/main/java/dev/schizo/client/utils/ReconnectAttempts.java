package dev.schizo.client.utils;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/** Client-thread retry accounting, retained across disconnect screen replacements. */
public final class ReconnectAttempts {
   private static final long STABLE_SESSION_NANOS = TimeUnit.SECONDS.toNanos(30L);
   private String address;
   private int attempts;
   private Object joinedSession;
   private long joinedSinceNanos;

   public void select(String address) {
      if (!Objects.equals(this.address, address)) {
         this.address = address;
         this.attempts = 0;
         this.endConnection();
      }
   }

   /** An accepted connection replaces the observation, not the same endpoint's retry budget. */
   public void beginConnection(String address) {
      this.select(address);
      this.endConnection();
   }

   /** Do not retain a disconnected listener or its stability clock. */
   public void endConnection() {
      this.joinedSession = null;
      this.joinedSinceNanos = 0L;
   }

   /** Brief joins must not replenish the retry budget. Only a stable, identical session can do so. */
   public void observeJoined(Object session, long nowNanos) {
      if (session == null || this.attempts == 0) {
         this.endConnection();
         return;
      }
      if (this.joinedSession != session) {
         this.joinedSession = session;
         this.joinedSinceNanos = nowNanos;
         return;
      }
      if (nowNanos - this.joinedSinceNanos >= STABLE_SESSION_NANOS) {
         this.attempts = 0;
         this.endConnection();
      }
   }

   public boolean claim(int maximum) {
      if (this.attempts >= maximum) return false;
      this.attempts++;
      return true;
   }

   public boolean exhausted(int maximum) {
      return this.attempts >= maximum;
   }

   public double delaySeconds(double configured, boolean backoff) {
      if (!backoff || this.attempts == 0) return configured;
      return Math.min(Math.max(60.0, configured), Math.max(1.0, configured) * (1L << Math.min(6, this.attempts)));
   }

   public void reset() {
      this.address = null;
      this.attempts = 0;
      this.endConnection();
   }

}
