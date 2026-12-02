package dev.schizo.client.gui.screens;

import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/** Capture is determined before validation; cancellation must not reroute the event. */
final class EditorInputRouting {
   private EditorInputRouting() {}

   static <T> boolean consume(T owner, UnaryOperator<T> validate, Consumer<T> dispatch) {
      if (owner == null) return false;
      T editor = validate.apply(owner);
      if (editor != null) dispatch.accept(editor);
      return true;
   }
}
