package dev.schizo.client.gametest;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.events.bus.EventFailureTracker;
import dev.schizo.client.gui.panels.ModuleCategoryPanel;
import dev.schizo.client.gui.screens.ClickGuiScreen;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.gui.screens.PerformanceCenterScreen;
import dev.schizo.client.modules.ModuleCategory;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Opt-in integrated stress beyond the existing HUD-editor and single-reload coverage. */
@SuppressWarnings("UnstableApiUsage")
final class TitanGuiLifecycleStress {
   private TitanGuiLifecycleStress() {}

   static void verify(ClientGameTestContext context) {
      final int cycles = 12;
      final long failures = EventFailureTracker.GLOBAL.totalFailures();
      final long categories = Arrays.stream(ModuleCategory.values())
         .filter(category -> category != ModuleCategory.HUD).count();
      try {
         for (int cycle = 0; cycle < cycles; cycle++) {
            context.setScreen(ClickGuiScreen::new);
            context.waitForScreen(ClickGuiScreen.class);
            awaitEntry(context);
            if (cycle % 4 == 0) {
               reloadResources(context);
               context.waitForScreen(ClickGuiScreen.class);
               awaitEntry(context);
            }
            final int iteration = cycle;
            context.runOnClient(minecraft -> {
               var screen = (ClickGuiScreen)minecraft.screen;
               if (screen.getPanels().size() != categories
                  || screen.getPanels().stream().anyMatch(panel -> !(panel instanceof ModuleCategoryPanel))) {
                  throw new AssertionError("TITAN category layout changed at cycle " + iteration);
               }
            });
            context.setScreen(PerformanceCenterScreen::new);
            context.waitForScreen(PerformanceCenterScreen.class);
            awaitEntry(context);
            context.setScreen(() -> null);
            context.waitForScreen(null);
            context.waitTicks(2);
            if (EventFailureTracker.GLOBAL.totalFailures() != failures) {
               throw new AssertionError("TITAN event failure count increased at cycle " + cycle);
            }
         }
      } finally {
         context.setScreen(() -> null);
         context.waitForScreen(null);
      }
      ClientAccess.logger.info("TITAN completed 12 ClickGUI/Performance Center cycles and 3 resource reloads.");
   }

   private static void reloadResources(ClientGameTestContext context) {
      var pending = new AtomicReference<CompletableFuture<Void>>();
      context.runOnClient(minecraft -> pending.set(minecraft.reloadResourcePacks()));
      for (int tick = 0; tick < 300 && !pending.get().isDone(); tick++) context.waitTicks(1);
      if (!pending.get().isDone()) throw new AssertionError("TITAN resource reload timed out");
      pending.get().join();
      var dismissed = new AtomicBoolean();
      for (int tick = 0; tick < 300 && !dismissed.get(); tick++) {
         context.waitTicks(1);
         context.runOnClient(minecraft -> dismissed.set(minecraft.getOverlay() == null));
      }
      if (!dismissed.get()) throw new AssertionError("TITAN resource overlay did not dismiss");
   }

   private static void awaitEntry(ClientGameTestContext context) {
      var settled = new AtomicBoolean();
      for (int tick = 0; tick < 40; tick++) {
         context.runOnClient(minecraft -> settled.set(minecraft.screen instanceof ClientScreen screen
            && !screen.isClosing() && screen.getTransitionOpacity() >= 1.0F));
         if (settled.get()) return;
         context.waitTicks(1);
      }
      throw new AssertionError("TITAN screen transition did not settle");
   }
}
