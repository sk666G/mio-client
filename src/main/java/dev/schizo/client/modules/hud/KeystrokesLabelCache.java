package dev.schizo.client.modules.hud;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/** One retained display label per HUD key, invalidated by binding or language changes. */
final class KeystrokesLabelCache<T> {
   static final long REFRESH_NANOS = 1_000_000_000L;
   private final Function<T, String> translate;
   private final String fallback;
   private T binding;
   private Object key;
   private Object language;
   private long checkedAt;
   private String label;

   KeystrokesLabelCache(Function<T, String> translate, String fallback) {
      this.translate = Objects.requireNonNull(translate);
      this.fallback = Objects.requireNonNull(fallback);
   }

   String resolve(T binding, Object key, Object language, long now) {
      if (this.label != null && this.binding == binding && Objects.equals(this.key, key)
            && this.language == language && now - this.checkedAt >= 0L
            && now - this.checkedAt < REFRESH_NANOS) return this.label;
      String next = this.translate.apply(binding).toUpperCase(Locale.ROOT);
      this.binding = binding;
      this.key = key;
      this.language = language;
      this.checkedAt = now;
      this.label = next.isBlank() ? this.fallback : next;
      return this.label;
   }
}
