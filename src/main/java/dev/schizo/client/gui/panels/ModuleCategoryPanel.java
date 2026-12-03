/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.panels;

import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.NamedFeature;
import dev.schizo.client.gui.GuiElement;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.gui.screens.PaletteMatcher;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

public class ModuleCategoryPanel extends Panel implements ClientAccess {
   public ModuleCategory category;
   private final QueryMatchCache<GuiElement> searchMatches = new QueryMatchCache<>();

   private void populateModules() {
      List<Module> modules = (List<Module>)ClientContext.moduleRegistry.getRegistry();
      modules.stream()
         .filter(module -> module.getCategory() == this.category)
         .sorted(Comparator.comparing(NamedFeature::getName))
         .forEach(module -> {
            ModuleComponent component = new ModuleComponent(module, this, 0);
            this.children.add(component);
         });
   }

   public ModuleCategoryPanel(ModuleCategory category) {
      super(FontRenderer.capitalize(category.getName()));
      this.category = category;
      this.populateModules();
   }

   @Override
   public void init() {
      this.searchMatches.clear();
      this.updateLayout();
      super.init();
   }

   /** Screen prepass, before drag placement, backdrop masks and hover ownership. */
   public final void prepareCategoryFrame() {
      this.prepareFrameGeometry();
   }

   /** Only called by the screen after its category prepass. */
   public final void drawPreparedCategoryFrame(com.mojang.blaze3d.vertex.PoseStack poses, double mouseX, double mouseY) {
      this.renderPreparedFrame(poses, mouseX, mouseY);
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      if (this.isDocked()) return super.isMouseOver(mouseX, mouseY);
      return PanelBounds.containsFloatingArea(this.getX(), this.getY(), this.getWidth(),
         this.getVisibleHeight(), mouseX, mouseY);
   }

   @Override
   public boolean isMouseOverHeader(double mouseX, double mouseY) {
      if (this.isDocked()) return super.isMouseOverHeader(mouseX, mouseY);
      return PanelBounds.containsFloatingArea(this.getX(), this.getY(), this.getWidth(),
         this.getHeaderHeight(), mouseX, mouseY);
   }

   public boolean hasSearchMatches() {
      Predicate<GuiElement> visible = this.sampleChildVisibility();
      for (GuiElement child : this.children) {
         if (visible.test(child)) return true;
      }
      return false;
   }

   @Override
   protected Predicate<GuiElement> sampleChildVisibility() {
      String query = ClientContext.getClickGui().getNormalizedSearchQuery();
      if (query.isEmpty()) {
         this.searchMatches.clearIfPresent();
         return child -> true;
      }
      return child -> this.matchesQuery(child, query);
   }

   @Override
   protected boolean isChildVisible(GuiElement child) {
      String query = ClientContext.getClickGui().getNormalizedSearchQuery();
      if (query.isEmpty()) {
         this.searchMatches.clearIfPresent();
         return true;
      }
      return this.matchesQuery(child, query);
   }

   private boolean matchesQuery(GuiElement child, String query) {
      if (child instanceof ModuleComponent) {
         return this.searchMatches.matches(query, child, (element, text) -> matchesModule(((ModuleComponent)element).getModule(), text));
      }
      return true;
   }

   private static boolean matchesModule(Module module, String query) {
      StringBuilder context = new StringBuilder(module.getDescription());
      for (String alias : module.getAliases()) context.append(' ').append(alias);
      for (var setting : module.getSettings()) {
         context.append(' ').append(setting.getName()).append(' ').append(setting.getConfigName());
      }
      return PaletteMatcher.matchesModule(module.getName(), context.toString(), query);
   }
}
