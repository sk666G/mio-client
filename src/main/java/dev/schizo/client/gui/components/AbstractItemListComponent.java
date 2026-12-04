/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.components;

import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.components.AbstractComponent;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

public abstract class AbstractItemListComponent<T> extends AbstractComponent {
   protected final List<T> entries;
   protected final Predicate<T> filter;
   private T selection = null;
   private double scrollPosition;
   // Reuse a tiny snapshot of the last rendered rows, not a second catalog.
   private final List<T> renderedRows = new ArrayList<>(8);
   private int renderedOffset = -1;

   public AbstractItemListComponent(Panel panel, Predicate<T> filter, int initialCapacity) {
      super(panel);
      this.entries = new ArrayList<>(initialCapacity);
      this.filter = filter;
   }

   public abstract String getEntryLabel(T entry);

   public abstract ItemStack getEntryIcon(T entry);

   @Override
   public void render(PoseStack stack, double mouseX, double mouseY) {
      this.renderedOffset = -1;
      this.renderedRows.clear();
      super.render(stack, mouseX, mouseY);
      stack.pushPose();
      try {
         stack.translate(this.panel.getX() + 1, this.panel.getY() + this.yOffset, 0.0F);
         this.clampScrollOffset();
         int scrollOffset = ItemListLayout.visibleOffset(this.scrollPosition, this.entries.size());
         int hoveredEntry = this.isMouseOver(mouseX, mouseY)
            ? ItemListLayout.entryAt(mouseY - this.panel.getY() - this.yOffset, scrollOffset, this.entries.size())
            : -1;
         GuiDrawUtils.flush();

         for (int row = 0; row < 8 && scrollOffset + row < this.entries.size(); row++) {
            T entry = this.entries.get(scrollOffset + row);
            Color textColor = Color.white;
            String label = this.getEntryLabel(entry);
            int hoverTextOffset = hoveredEntry == scrollOffset + row ? 0 : 1;
            GuiDrawUtils.drawItem(stack, this.getEntryIcon(entry), 1.0F, 16 * row, 0.0F);
            FontRenderer.INSTANCE.drawWithShadow(
               stack,
               this.truncateLabel(label),
               20.0F,
               (16 - FontRenderer.INSTANCE.getHeight()) / 2.0F + hoverTextOffset + 16 * row,
               textColor
            );
            this.renderedRows.add(entry);
         }
         this.renderedOffset = scrollOffset;
      } finally {
         stack.popPose();
      }
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      super.mouseClicked(mouseX, mouseY, button);
      this.selection = null;
      if (button == 0 && this.isMouseOver(mouseX, mouseY)) {
         this.clampScrollOffset();
         this.selection = ItemListLayout.selectionFromRenderedRows(button,
            mouseY - this.panel.getY() - this.yOffset,
            ItemListLayout.visibleOffset(this.scrollPosition, this.entries.size()), this.entries,
            this.renderedOffset, this.renderedRows, this::canSelectEntry);
      }
   }

   @Override
   public boolean isMouseOver(double mouseX, double mouseY) {
      return this.panel.isExpanded() && ItemListLayout.hit(mouseX, mouseY, this.panel.getX(),
         this.panel.getWidth(), this.panel.getY() + this.yOffset, this.getHeight(),
         this.panel.getY() + this.panel.getHeaderHeight(), this.panel.getY() + this.panel.getVisibleHeight());
   }

   @Override
   public void mouseScrolled(double mouseX, double mouseY, double scrollAmount) {
      super.mouseScrolled(mouseX, mouseY, (double)scrollAmount);
      if (this.isMouseOver(mouseX, mouseY)) {
         this.scrollPosition = ItemListLayout.scrollBy(this.scrollPosition, scrollAmount, this.entries.size());
      }
   }

   private void clampScrollOffset() {
      this.scrollPosition = ItemListLayout.scrollBy(this.scrollPosition, 0, this.entries.size());
   }

   private String truncateLabel(String label) {
      return ItemListLayout.fitLabel(label, this.getPanel().getWidth() - 20.0F, text -> FontRenderer.INSTANCE.getWidth(text));
   }

   protected boolean canSelectEntry(T entry) {
      return this.filter.test(entry);
   }

   /** Consume a click once; an intervening filter/catalog change must not revive it. */
   public T getSelectedEntry() {
      T selected = this.selection;
      this.selection = null;
      return selected != null && this.panel.isExpanded() && this.entries.contains(selected)
         && this.canSelectEntry(selected) ? selected : null;
   }

   @Override
   public void cancelInput() {
      this.selection = null;
      this.renderedOffset = -1;
      this.renderedRows.clear();
      super.cancelInput();
   }

   @Override
   public int getBaseHeight() {
      return 128;
   }

}
