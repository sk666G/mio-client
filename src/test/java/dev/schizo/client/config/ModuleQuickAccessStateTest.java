package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ModuleQuickAccessStateTest {
   @Test
   void togglesFavoritesAndPreservesInsertionOrder() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();

      assertTrue(state.addFavorite("AutoCrystal"));
      assertTrue(state.addFavorite("Surround"));
      assertFalse(state.addFavorite("AutoCrystal"));
      assertEquals(List.of("AutoCrystal", "Surround"), state.getFavorites());

      assertFalse(state.toggleFavorite("AutoCrystal"));
      assertTrue(state.toggleFavorite("Speed"));
      assertEquals(List.of("Surround", "Speed"), state.getFavorites());
   }

   @Test
   void keepsRecentlyEnabledModulesNewestFirstAndMovesDuplicatesToFront() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      state.recordRecentlyUsed("Speed");
      state.recordRecentlyUsed("Surround");
      state.recordRecentlyUsed("Speed");

      assertEquals(List.of("Speed", "Surround"), state.getRecentlyUsed());
      assertEquals(0, state.getRecentIndex("Speed"));
      assertEquals(1, state.getRecentIndex("Surround"));
   }

   @Test
   void enforcesFavoriteAndRecentCaps() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      for (int index = 0; index < 140; index++) {
         state.addFavorite("Favorite" + index);
         state.recordRecentlyUsed("Module" + index);
      }

      assertEquals(ModuleQuickAccessState.MAX_FAVORITES, state.getFavorites().size());
      assertEquals(ModuleQuickAccessState.MAX_RECENT, state.getRecentlyUsed().size());
      assertEquals(-1, state.getFavoriteIndex("Favorite0"));
      assertEquals(-1, state.getRecentIndex("Module0"));
      assertEquals("Favorite139", state.getFavorites().getLast());
      assertEquals("Module139", state.getRecentlyUsed().getFirst());
   }

   @Test
   void replacesStateWithBoundedAndValidatedCollections() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      state.replace(
         List.of("A", "B", "A", "", "C"),
         List.of("RecentA", "RecentB", "RecentA", " ")
      );

      assertEquals(List.of("A", "B", "C"), state.getFavorites());
      assertEquals(List.of("RecentB", "RecentA"), state.getRecentlyUsed());
   }

   @Test
   void failedReplacementPreservesBothPreviouslyCommittedCollections() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      state.replace(List.of("OldFavorite"), List.of("OldRecent"));
      var before = state.snapshot();
      List<String> broken = new java.util.AbstractList<>() {
         @Override public int size() { return 2; }
         @Override public String get(int index) {
            if (index == 0) return "NewRecent";
            throw new IllegalStateException("read failed");
         }
      };

      assertThrows(IllegalStateException.class, () -> state.replace(List.of("NewFavorite"), broken));
      assertEquals(before, state.snapshot());
      state.replace(List.of("NewFavorite"), List.of("NewRecent"));
      assertEquals(List.of("NewFavorite"), state.getFavorites());
      assertEquals(List.of("NewRecent"), state.getRecentlyUsed());
   }

   @Test
   void combinedSnapshotIsImmutableAndDetachedFromLaterReplacement() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      state.replace(List.of("Favorite"), List.of("Recent"));
      var snapshot = state.snapshot();
      state.replace(List.of("Different"), List.of("New"));
      assertEquals(List.of("Favorite"), snapshot.favorites());
      assertEquals(List.of("Recent"), snapshot.recentlyUsed());
      assertThrows(UnsupportedOperationException.class, () -> snapshot.favorites().clear());
      assertThrows(UnsupportedOperationException.class, () -> snapshot.recentlyUsed().clear());
   }

   @Test
   void clearOperationsDoNotAffectTheOtherCollection() {
      ModuleQuickAccessState state = new ModuleQuickAccessState();
      state.addFavorite("Favorite");
      state.recordRecentlyUsed("Recent");

      state.clearFavorites();
      assertTrue(state.getFavorites().isEmpty());
      assertEquals(List.of("Recent"), state.getRecentlyUsed());

      state.clearRecentlyUsed();
      assertTrue(state.getRecentlyUsed().isEmpty());
   }
}
