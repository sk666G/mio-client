package dev.schizo.client.utils;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/** A disconnect screen owns one immutable endpoint snapshot and at most one connection launch. */
public final class ReconnectTarget<T> {
   private final T data;
   private final String address;
   private boolean started;

   public ReconnectTarget(T data, String address) {
      this.data = data;
      this.address = address;
   }

   public T data() {
      return this.data;
   }

   public String address() {
      return this.address;
   }

   public boolean canStart(boolean activeScreen, T currentData, String currentAddress) {
      return activeScreen && !this.started && this.data != null
         && this.address != null && !this.address.isBlank()
         && this.data == currentData && Objects.equals(this.address, currentAddress);
   }

   public boolean tryStart(boolean activeScreen, T currentData, String currentAddress, BooleanSupplier permit) {
      if (!this.canStart(activeScreen, currentData, currentAddress) || !permit.getAsBoolean()) {
         return false;
      }
      this.started = true;
      return true;
   }

   public static String formatAddress(String host, int port) {
      String literal = host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host;
      return literal + ":" + port;
   }
}
