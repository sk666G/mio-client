package dev.schizo.client.utils;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TravelSessionTest {
   @Test
   void worldChangesAndTeleportsCannotInflateTravelDistance() {
      var session = new TravelSession();
      Object player = new Object(), level = new Object();
      session.sample(player, level, 0, 0, 0, 10);
      session.sample(player, level, 3, 4, 0, 1_000_000_010L);
      assertEquals(5, session.snapshot(1_000_000_010L).distance());
      session.sample(player, level, 1000, 4, 0, 2_000_000_010L);
      assertEquals(5, session.snapshot(2_000_000_010L).distance());
      assertEquals(1, session.snapshot(2_000_000_010L).discontinuities());
      session.sample(player, new Object(), 1000, 4, 0, 3_000_000_010L);
      assertEquals(0, session.snapshot(3_000_000_010L).distance());
      session.clear();
      assertEquals(0, session.snapshot(4_000_000_010L).seconds());
   }
   @Test
   void frameOnlyWorldLossAndReplacementClearBeforeNextPlayerTick() {
      var session = new TravelSession();
      Object player = new Object(), level = new Object();
      session.sample(player, level, 0, 0, 0, 1);
      session.sample(player, level, 10, 0, 0, 1_000_000_001L);
      session.invalidateUnlessOwnedBy(player, level);
      assertEquals(10, session.snapshot(1_000_000_001L).distance());
      session.invalidateUnlessOwnedBy(player, new Object());
      assertEquals(new TravelSession.Snapshot(0, 0, 0), session.snapshot(2_000_000_001L));
      session.sample(player, level, 0, 0, 0, 3_000_000_001L);
      session.invalidateUnlessOwnedBy(null, null);
      assertEquals(new TravelSession.Snapshot(0, 0, 0), session.snapshot(4_000_000_001L));
   }

   @Test
   void repeatedPlayerReplacementCannotRetainOldSessionState() {
      var session = new TravelSession();
      Object level = new Object();
      for (int i = 0; i < 1000; i++) {
         Object player = new Object();
         session.sample(player, level, 0, 0, 0, 1);
         session.sample(player, level, 3, 4, 0, 2);
         assertEquals(5, session.snapshot(2).distance());
         session.invalidateUnlessOwnedBy(new Object(), level);
         assertEquals(new TravelSession.Snapshot(0, 0, 0), session.snapshot(3));
      }
   }

   @Test
   void storedIdentityReferencesAreNonOwningAndClearedDeterministically() throws Exception {
      var session = new TravelSession();
      Object player = new Object(), level = new Object();
      session.sample(player, level, 0, 0, 0, 1);
      for (String name : new String[]{"player", "level"}) {
         var field = TravelSession.class.getDeclaredField(name);
         field.setAccessible(true);
         assertInstanceOf(java.lang.ref.WeakReference.class, field.get(session));
         assertSame(name.equals("player") ? player : level,
            ((java.lang.ref.WeakReference<?>)field.get(session)).get());
      }
      session.invalidateUnlessOwnedBy(null, null);
      for (String name : new String[]{"player", "level"}) {
         var field = TravelSession.class.getDeclaredField(name);
         field.setAccessible(true);
         assertNull(field.get(session));
      }
   }
}
