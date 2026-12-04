package dev.schizo.client.commands;

/** Identifies local commands whose arguments must never enter chat history or syntax diagnostics. */
public final class SensitiveCommandInput {
   private SensitiveCommandInput() {}

   public static boolean isSensitive(String command) {
      if (command == null) return false;
      String[] words = command.stripLeading().split("\\s+", 3);
      return words.length >= 2 && "webhook".equalsIgnoreCase(words[0])
         && ("set".equalsIgnoreCase(words[1]) || "telegram".equalsIgnoreCase(words[1]));
   }

   public static boolean isSensitiveChat(String message, String prefix) {
      return message != null && prefix != null && !prefix.isEmpty()
         && message.startsWith(prefix) && isSensitive(message.substring(prefix.length()));
   }
}
