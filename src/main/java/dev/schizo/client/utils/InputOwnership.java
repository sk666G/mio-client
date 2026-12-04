package dev.schizo.client.utils;

import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;
import org.lwjgl.glfw.GLFW;

/** Ownership rules for discrete global client input, independent of Minecraft state. */
public final class InputOwnership {
   private InputOwnership() {}

   public static boolean canDispatchPress(int action, boolean correctWindow, boolean screenOpen,
      BooleanSupplier focused) {
      return action == GLFW.GLFW_PRESS && correctWindow && !screenOpen && focused.getAsBoolean();
   }

   /** A listener that opens a screen must not pass the opening press on to gameplay. */
   public static boolean cancelVanillaPress(boolean cancelled, boolean screenOpenAfterDispatch) {
      return cancelled || screenOpenAfterDispatch;
   }

   public static boolean validKeyCode(int code) {
      return code >= GLFW.GLFW_KEY_SPACE && code <= GLFW.GLFW_KEY_LAST;
   }

   public static boolean validMouseButton(int button) {
      return button >= GLFW.GLFW_MOUSE_BUTTON_1 && button <= GLFW.GLFW_MOUSE_BUTTON_LAST;
   }

   public static boolean eitherModifierDown(int left, int right, IntPredicate physicallyDown) {
      return physicallyDown.test(left) || physicallyDown.test(right);
   }
}
