package dev.schizo.client.gui.components;

/** Explicit keyboard operations for focusable setting headers. */
public interface KeyboardSettingControl {
   enum Action { ACTIVATE, DECREASE, INCREASE, SECONDARY }
   boolean keyboardAction(Action action);
}
