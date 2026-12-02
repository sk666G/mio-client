package dev.schizo.client.gui.components;

import dev.schizo.client.modules.Keybind;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/** One retained label per row; the display name depends on the default locale. */
final class KeybindLabelCache {
   private final Function<Keybind, String> resolveName;
   private Keybind binding;
   private String prefix;
   private Locale locale;
   private boolean bracketed;
   private String label;

   KeybindLabelCache() {
      this(Keybind::getDisplayName);
   }

   KeybindLabelCache(Function<Keybind, String> resolveName) {
      this.resolveName = Objects.requireNonNull(resolveName);
   }

   String format(Keybind binding, String prefix, boolean bracketed) {
      return this.format(binding, prefix, bracketed, Locale.getDefault());
   }

   String format(Keybind binding, String prefix, boolean bracketed, Locale locale) {
      if (this.label != null && binding.equals(this.binding) && prefix.equals(this.prefix)
         && bracketed == this.bracketed && locale.equals(this.locale)) return this.label;
      String name = this.resolveName.apply(binding);
      String next = bracketed ? prefix + "[" + name.toUpperCase(Locale.ROOT) + "]"
         : prefix + ": " + name;
      this.binding = binding;
      this.prefix = prefix;
      this.bracketed = bracketed;
      this.locale = locale;
      this.label = next;
      return next;
   }
}
