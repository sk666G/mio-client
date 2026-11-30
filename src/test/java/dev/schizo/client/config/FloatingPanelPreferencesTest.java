package dev.schizo.client.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FloatingPanelPreferencesTest {
   @Test void positionsRoundTripAcrossViewportSizes() {
      var p = FloatingPanelPreferences.Position.capture(250, 90, 500, 300);
      assertEquals(250, p.restoreX(500));
      assertEquals(90, p.restoreY(300));
      assertEquals(500, p.restoreX(1000));
      assertEquals(45, p.restoreY(150));
      assertEquals(0, p.restoreY(0));
      assertEquals(0, FloatingPanelPreferences.Position.capture(-10, 10, 500, 0).restoreX(500));
      assertEquals(112, new FloatingPanelPreferences.Position(1, 1).restoreX(112.75));
   }

   @Test void detachedSnapshotsAndResetRoundTrip() {
      var original = new FloatingPanelPreferences();
      var position = new FloatingPanelPreferences.Position(0.23, 0.9);
      original.put("RENDER", position);
      var snapshot = original.toJson();
      original.clear();
      assertNull(original.get("RENDER"));
      original.fromJson(snapshot);
      assertEquals(position, original.get("RENDER"));
      assertEquals(snapshot, original.toJson());
   }

   @Test void rejectsMalformedDocumentsWithoutPartialMutation() {
      var prefs = new FloatingPanelPreferences();
      var existing = new FloatingPanelPreferences.Position(0.1, 0.2);
      prefs.put("CLIENT", existing);
      for (String invalid : new String[]{
         "{\"version\":2,\"panels\":{}}",
         "{\"version\":1.00000000000000000001,\"panels\":{}}",
         "{\"version\":1,\"panels\":{\"RENDER\":{\"x\":0.5,\"y\":0.5},\"CLIENT\":{\"x\":2,\"y\":0}}}",
         "{\"version\":1,\"panels\":{\"RENDER\":{\"x\":\"0.5\",\"y\":0}}}",
         "{\"version\":1,\"panels\":{\"RENDER\":{\"x\":1e999,\"y\":0}}}"
      }) {
         var json = JsonParser.parseString(invalid);
         assertThrows(IllegalArgumentException.class, () -> prefs.validateForLoad(json));
         assertThrows(IllegalArgumentException.class, () -> prefs.fromJson(json));
         assertEquals(existing, prefs.get("CLIENT"));
         assertNull(prefs.get("RENDER"));
      }
   }
}
