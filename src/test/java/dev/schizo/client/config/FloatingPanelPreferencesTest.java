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
   @Test void savesStackOrderAndCollapseWithoutAliasingCallerState() {
      var prefs = new FloatingPanelPreferences();
      var order = new java.util.ArrayList<>(java.util.List.of("RENDER", "CLIENT", "MISC"));
      prefs.setOrder(order);
      prefs.setCollapsed("CLIENT", true);
      order.clear();
      var snapshot = prefs.toJson();
      prefs.clear();
      assertFalse(prefs.isCollapsed("CLIENT"));
      assertTrue(prefs.order().isEmpty());
      prefs.fromJson(snapshot);
      assertTrue(prefs.isCollapsed("CLIENT"));
      assertFalse(prefs.isCollapsed("RENDER"));
      assertEquals(java.util.List.of("RENDER", "CLIENT", "MISC"), prefs.order());
      assertThrows(UnsupportedOperationException.class, () -> prefs.order().clear());
   }

   @Test void acceptsOldVersionOneDocumentsAndRejectsDuplicateStackIdsAtomically() {
      var prefs = new FloatingPanelPreferences();
      prefs.setOrder(java.util.List.of("CLIENT"));
      prefs.setCollapsed("CLIENT", true);
      var original = prefs.toJson();
      var invalid = JsonParser.parseString("{\"version\":1,\"panels\":{},\"order\":[\"CLIENT\",\"CLIENT\"]}");
      assertThrows(IllegalArgumentException.class, () -> prefs.fromJson(invalid));
      assertEquals(original, prefs.toJson());
      prefs.fromJson(JsonParser.parseString("{\"version\":1,\"panels\":{}}"));
      assertTrue(prefs.order().isEmpty());
      assertFalse(prefs.isCollapsed("CLIENT"));
   }

   @Test void dragCommitsPositionAndOrderTogetherAndRoundTrips() {
      var prefs = new FloatingPanelPreferences();
      var stack = new java.util.ArrayList<>(java.util.List.of("CLIENT", "RENDER"));
      prefs.commitDrag("RENDER", 50, 75, 100, 100, stack);
      stack.clear();
      assertEquals(new FloatingPanelPreferences.Position(0.5, 0.75), prefs.get("RENDER"));
      assertEquals(java.util.List.of("CLIENT", "RENDER"), prefs.order());
      var restored = new FloatingPanelPreferences();
      restored.fromJson(prefs.toJson());
      assertEquals(prefs.toJson(), restored.toJson());
   }

   @Test void constrainedAxesPreservePriorPositionWhileOtherAxisMoves() {
      var prefs = new FloatingPanelPreferences();
      var stack = java.util.List.of("RENDER");
      prefs.put("RENDER", new FloatingPanelPreferences.Position(0.75, 0.8));
      prefs.commitDrag("RENDER", 0, 25, 0, 100, stack);
      assertEquals(new FloatingPanelPreferences.Position(0.75, 0.25), prefs.get("RENDER"));
      prefs.commitDrag("RENDER", 50, 0, 100, 0.5, stack);
      assertEquals(new FloatingPanelPreferences.Position(0.5, 0.25), prefs.get("RENDER"));
      prefs.commitDrag("RENDER", 0, 0, Double.NaN, Double.POSITIVE_INFINITY, stack);
      assertEquals(new FloatingPanelPreferences.Position(0.5, 0.25), prefs.get("RENDER"));
   }

   @Test void invalidDragOrderLeavesEntireLayoutUnchanged() {
      var prefs = new FloatingPanelPreferences();
      prefs.put("RENDER", new FloatingPanelPreferences.Position(0.3, 0.4));
      prefs.setOrder(java.util.List.of("RENDER", "CLIENT"));
      prefs.setCollapsed("CLIENT", true);
      var before = prefs.toJson();
      for (var invalid : java.util.List.of(java.util.List.of("CLIENT"),
         java.util.List.of("RENDER", "RENDER"), java.util.List.of("RENDER", "bad"))) {
         assertThrows(IllegalArgumentException.class,
            () -> prefs.commitDrag("RENDER", 99, 99, 100, 100, invalid));
         assertEquals(before, prefs.toJson());
      }
   }

   @Test void snapshotNeverObservesTornDragTransaction() throws InterruptedException {
      var prefs = new FloatingPanelPreferences();
      var first = java.util.List.of("CLIENT", "RENDER");
      var second = java.util.List.of("RENDER", "CLIENT");
      prefs.commitDrag("RENDER", 0, 0, 100, 100, first);
      var failed = new java.util.concurrent.atomic.AtomicReference<Throwable>();
      Thread writer = new Thread(() -> {
         try {
            for (int i = 0; i < 2000; i++) {
               boolean alternate = (i & 1) != 0;
               prefs.commitDrag("RENDER", alternate ? 100 : 0, 0, 100, 100, alternate ? second : first);
            }
         } catch (Throwable failure) { failed.set(failure); }
      });
      writer.start();
      try {
         for (int i = 0; i < 2000; i++) {
            var snapshot = prefs.toJson().getAsJsonObject();
            double x = snapshot.getAsJsonObject("panels").getAsJsonObject("RENDER").get("x").getAsDouble();
            String front = snapshot.getAsJsonArray("order").get(1).getAsString();
            assertEquals(x == 0 ? "RENDER" : "CLIENT", front);
         }
      } finally { writer.join(); }
      assertNull(failed.get());
   }
}
