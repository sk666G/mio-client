package dev.schizo.client.utils;

import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;

class InputOwnershipTest {
   @Test
   void onlyFocusedGameWindowFreshPressesReachGlobalListeners() {
      assertTrue(InputOwnership.canDispatchPress(GLFW.GLFW_PRESS, true, false, () -> true));
      assertFalse(InputOwnership.canDispatchPress(GLFW.GLFW_PRESS, true, false, () -> false));
      assertFalse(InputOwnership.canDispatchPress(GLFW.GLFW_PRESS, true, true, () -> true));
      assertFalse(InputOwnership.canDispatchPress(GLFW.GLFW_PRESS, false, false, () -> true));
      for (int action : new int[]{GLFW.GLFW_RELEASE, GLFW.GLFW_REPEAT}) {
         assertFalse(InputOwnership.canDispatchPress(action, true, false,
            () -> { throw new AssertionError("no native focus query for non-press"); }));
      }
      assertTrue(InputOwnership.canDispatchPress(GLFW.GLFW_PRESS, true, false, () -> true));
   }

   @Test
   void screenTransitionOrCancellationConsumesOpeningPress() {
      assertFalse(InputOwnership.cancelVanillaPress(false, false));
      assertTrue(InputOwnership.cancelVanillaPress(true, false));
      assertTrue(InputOwnership.cancelVanillaPress(false, true));
      assertTrue(InputOwnership.cancelVanillaPress(true, true));
   }

   @Test
   void modifiersAcceptEitherSideAndSimultaneousPresses() {
      for (int[] pair : new int[][]{
         {GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL},
         {GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT},
         {GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT}
      }) {
         assertFalse(InputOwnership.eitherModifierDown(pair[0], pair[1], key -> false));
         assertTrue(InputOwnership.eitherModifierDown(pair[0], pair[1], key -> key == pair[0]));
         assertTrue(InputOwnership.eitherModifierDown(pair[0], pair[1], key -> key == pair[1]));
         assertTrue(InputOwnership.eitherModifierDown(pair[0], pair[1], key -> true));
      }
   }

   @Test
   void outOfRangeCodesNeverReachNativePolling() {
      assertFalse(InputOwnership.validKeyCode(-1));
      assertFalse(InputOwnership.validKeyCode(GLFW.GLFW_KEY_SPACE - 1));
      assertFalse(InputOwnership.validKeyCode(GLFW.GLFW_KEY_LAST + 1));
      assertTrue(InputOwnership.validKeyCode(GLFW.GLFW_KEY_SPACE));
      assertTrue(InputOwnership.validKeyCode(GLFW.GLFW_KEY_LAST));
      assertFalse(InputOwnership.validMouseButton(-1));
      assertFalse(InputOwnership.validMouseButton(GLFW.GLFW_MOUSE_BUTTON_LAST + 1));
      assertTrue(InputOwnership.validMouseButton(GLFW.GLFW_MOUSE_BUTTON_1));
      assertTrue(InputOwnership.validMouseButton(GLFW.GLFW_MOUSE_BUTTON_LAST));
   }
}
