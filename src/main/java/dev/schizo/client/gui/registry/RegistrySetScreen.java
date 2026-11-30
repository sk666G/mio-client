/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.registry;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.screens.ClientScreen;
import dev.schizo.client.gui.components.ActionButtonComponent;
import dev.schizo.client.gui.CloseState;
import dev.schizo.client.utils.KeyUtils;
import dev.schizo.client.gui.components.StringSettingComponent;
import dev.schizo.client.settings.RegistrySetSetting;
import dev.schizo.client.settings.StringSetting;

import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public class RegistrySetScreen<E> extends ClientScreen {
   protected final RegistrySetSetting<E> registrySetting;
   private final RegistryListPanel availablePanel = new RegistryListPanel(
      "Available"
   );
   private final RegistryListPanel addedPanel = new RegistryListPanel(
      "Added"
   );
   private final Panel extraPanel = new RegistryListPanel(
      "Extra"
   );
   private final RegistryEntryCatalog.EntryList catalogEntries;
   protected final StringSettingComponent searchComponent = new StringSettingComponent(
      this.extraPanel,
      CloseState.ALWAYS_OPEN,
      this.createSearchSetting()
   );
   private final Screen parentScreen;
   private final RegistrySearchText searchText=new RegistrySearchText();
   private String lastLayoutQuery = "";

   public RegistrySetScreen(Screen parentScreen, RegistrySetSetting<E> registrySetting) {
      this.registrySetting = registrySetting;
      this.parentScreen = parentScreen;
      this.catalogEntries = RegistryEntryCatalog.entriesFor(
         registrySetting.getRegistry()
      );

      for (E entry : registrySetting.getRegistry()) {
         ResourceKey entryKey = (ResourceKey)(registrySetting.getRegistry()
            .getResourceKey(entry)
            .orElse(null));
         if (entryKey != null
            && !this.catalogEntries
               .contains(entry)) {
            this.addEntryPair(entryKey.identifier(), entry, false);
         }
      }

      for (Object catalogEntry : this.catalogEntries
         .orderedEntries()) {
         // The catalog is selected by the exact registry instance above.
         @SuppressWarnings("unchecked")
         E entry = (E)catalogEntry;
         ResourceKey<E> catalogEntryKey = registrySetting.getRegistry().getResourceKey(entry).orElse(null);
         if (catalogEntryKey != null) {
            this.addEntryPair(catalogEntryKey.identifier(), entry, true);
         }
      }

      this.initializePanels();
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (KeyUtils.isControlDown()
         && event.key()
            == 70) {
         this.searchComponent.beginEditing();
         return true;
      }

      return super.keyPressed(event);
   }

   @Override
   protected boolean usesExclusivePanelPointer() { return true; }

   @Override
   public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      String query = this.normalizedSearch();
      if (!query.equals(this.lastLayoutQuery)) {
         this.lastLayoutQuery = query;
         this.availablePanel.refreshRows();
         this.availablePanel.resetScroll();
      }
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   @Override
   public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
      boolean handled = super.mouseClicked(event, doubleClick);
      this.availablePanel.refreshRows();
      this.addedPanel.refreshRows();
      return handled;
   }

   @Override
   public void closeWithTransition() {
      if (this.parentScreen instanceof ClientScreen parentClientScreen) {
         parentClientScreen.open();
      } else {
         ClientAccess.schizoMinecraft.setScreen(
            this.parentScreen
         );
      }
   }

   private void addEntryPair(Identifier identifier, E entry, boolean prepend) {
      RegistryEntryComponent<E> availableEntry = new RegistryEntryComponent<>(
         this, this.availablePanel, identifier, entry, true
      );
      RegistryEntryComponent<E> addedEntry = new RegistryEntryComponent<>(
         this, this.addedPanel, identifier, entry, false
      );
      if (prepend) {
         this.availablePanel
            .getRegistry()
            .addFirst(availableEntry);
         this.addedPanel
            .getRegistry()
            .addFirst(addedEntry);
      } else {
         this.availablePanel
            .registerChild(
               availableEntry
            );
         this.addedPanel
            .registerChild(
               addedEntry
            );
      }
   }

   private void initializePanels() {
      this.addedPanel
         .setX(
            this.availablePanel
                  .getX()
               + this.availablePanel
                  .getWidth()
               + (3)
         );
      this.extraPanel
         .setX(
            this.addedPanel
                  .getX()
               + this.addedPanel
                  .getWidth()
               + (3)
         );
      this.getPanels()
         .add(this.availablePanel);
      this.getPanels()
         .add(this.addedPanel);
      this.getPanels()
         .add(this.extraPanel);
      this.extraPanel
         .registerChild(
            this.searchComponent
         );
      this.extraPanel.registerChild(new dev.schizo.client.gui.components.ButtonComponent(this.extraPanel,
         () -> "Selected: " + this.registrySetting.getValue().size()));
      this.extraPanel
         .registerChild(
            new ActionButtonComponent(
               this.extraPanel,
               "Clear",
               () -> this.registrySetting.modifyEntries(Set::clear)
            )
         );
   }

   String normalizedSearch() { return searchText.query(searchComponent.getText()); }

   private StringSetting createSearchSetting() {
      return new StringSetting("Search", "");
   }

}
