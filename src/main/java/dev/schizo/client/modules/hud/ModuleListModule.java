/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.hud;

import dev.schizo.client.modules.client.HUDModule.ModuleSortMode;

import dev.schizo.client.ClientContext;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.LocalPlayerTickEvent;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.managers.ModuleRegistry;
import dev.schizo.client.modules.HudWidgetModule;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.client.HUDModule;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.EnumSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.settings.options.HudAnchor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class ModuleListModule extends HudWidgetModule {
   public final Setting<Boolean> onlyBoundSetting;
   public final Setting<ModuleSortMode> sortSetting;
   private final List<ModuleListHudRow> moduleRows;

   @Override
   public void onEnable() {
      this.moduleRows.clear();
      ModuleRegistry registry = ClientContext.moduleRegistry;
      Stream<ModuleListHudRow> rowsStream = ((List<Module>)registry.getRegistry()).stream()
         .map(registeredModule -> new ModuleListHudRow(this, registeredModule));
      rowsStream.forEach(this.moduleRows::add);
   }

   @EventHandler
   public void onLocalPlayerTickEvent(LocalPlayerTickEvent event) {
      boolean byLength = this.sortSetting.getValue() != HUDModule.ModuleSortMode.ALPHABET;
      FontRenderer font = FontRenderer.INSTANCE;
      // Vanilla font objects may survive resource reloads with changed glyph widths.
      Object identity = byLength && font.isCustomRendererAvailable() ? font.measurementIdentity() : null;
      for (ModuleListHudRow row : this.moduleRows) row.refreshSortKey(byLength, font, identity);
      HudListWork.sortIfNeeded(this.moduleRows, byLength ? LENGTH_ORDER : ALPHABET_ORDER);
   }

   private static final Comparator<ModuleListHudRow> LENGTH_ORDER =
      Comparator.comparingDouble(row -> -row.sortWidth());
   private static final Comparator<ModuleListHudRow> ALPHABET_ORDER =
      Comparator.comparing(ModuleListHudRow::sortLabel);

   public ModuleListModule() {
      super("ModuleList", new String[]{"arraylist"});

      this.onlyBoundSetting = this.add(new BooleanSetting("OnlyBound", false));

      this.sortSetting = this.add(new EnumSetting<>("Sort", HUDModule.ModuleSortMode.LENGTH));
      this.moduleRows = new ArrayList<>();
      this.setRenderer(
         new HudTextListRenderer(this, this.moduleRows)
      );

      this.getRenderer()
         .setAnchor(HudAnchor.TOP_RIGHT);
   }

}
