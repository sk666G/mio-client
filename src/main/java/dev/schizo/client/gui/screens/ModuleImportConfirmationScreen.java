/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.screens;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.config.ConfigImportTransaction;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.components.ActionButtonComponent;
import dev.schizo.client.gui.components.ButtonComponent;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.modules.Module;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

public class ModuleImportConfirmationScreen extends ClientScreen {
   private final Screen returnScreen;
   private final Module module;
   private final JsonObject moduleJson;
   private String importStatus;

   public ModuleImportConfirmationScreen(Screen previousScreen, Module targetModule, JsonObject importedJson) {
      this.returnScreen = previousScreen;
      this.module = targetModule;
      this.moduleJson = importedJson.deepCopy();
      Panel confirmationPanel = new Panel("Confirmation");
      ButtonComponent moduleLabel = new ButtonComponent(
         confirmationPanel,
         () -> this.importStatus == null ? "Module: " + targetModule.getName() : this.importStatus
      );
      ActionButtonComponent importButton = new ActionButtonComponent(
         confirmationPanel, "Import", this::importModule
      );
      ActionButtonComponent cancelButton = new ActionButtonComponent(
         confirmationPanel, "Cancel", this::closeWithTransition
      );
      GuiElement[] children = {moduleLabel, importButton, cancelButton};
      confirmationPanel.addChildren(children);
      this.getPanels()
         .add(confirmationPanel);
   }

   private void importModule() {
      try {
         ConfigImportTransaction.applyModule(this.module, this.moduleJson);
         this.closeWithTransition();
      } catch (RuntimeException failure) {
         ClientAccess.logger.warn("Module preset import failed", failure);
         this.importStatus = "Import failed";
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 257) {
         this.importModule();
         return true;
      }

      return super.keyPressed(event);
   }

   @Override
   public void closeWithTransition() {
      if (this.returnScreen instanceof ClientScreen clientScreen) {
         clientScreen.open();
      } else {
         ClientAccess.schizoMinecraft.setScreen(
            this.returnScreen
         );
      }
   }

}
