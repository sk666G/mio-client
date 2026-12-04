package dev.schizo.client.commands;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SensitiveCommandInputTest {
   @Test
   void excludesCredentialCommandsWithCustomPrefixes() {
      assertTrue(SensitiveCommandInput.isSensitiveChat(";webhook set https://example.test/secret", ";"));
      assertTrue(SensitiveCommandInput.isSensitiveChat("!webhook telegram fake-token 123", "!"));
      assertTrue(SensitiveCommandInput.isSensitiveChat("::webhook telegram fake-token", "::"));
      assertTrue(SensitiveCommandInput.isSensitive("webhook telegram"));
      assertTrue(SensitiveCommandInput.isSensitive("  WEBHOOK SET"));
   }

   @Test
   void leavesOrdinaryHistoryAndNoncredentialCommandsAlone() {
      assertFalse(SensitiveCommandInput.isSensitiveChat("webhook set something", ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat(";webhook status", ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat(";say webhook set something", ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat(";webhook settings", ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat(";webhook get", ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat(null, ";"));
      assertFalse(SensitiveCommandInput.isSensitiveChat("webhook set x", ""));
   }
}
