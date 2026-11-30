/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.gui.registry;

import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.gui.components.ComponentFlag;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.client.gui.components.ButtonComponent;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.gui.ScissorStack;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

class RegistryEntryComponent<E> extends ButtonComponent {
   protected final FloatAnimation hoverScrollAnimation = new FloatAnimation();
   private final RegistrySetScreen<E> screen;
   private final E entry;
   private final Identifier identifier;
   private final String normalizedLabel,normalizedId;
   private ItemStack iconStack;
   private final boolean availableEntry;
   private boolean visible;
   private Object measuredFont;
   private float labelWidth;

   public RegistryEntryComponent(RegistrySetScreen<E> screen, Panel panel, Identifier identifier, E entry, boolean availableEntry) {
      super(
         panel,
         createLabel(identifier)
      );
      this.screen = screen;
      this.entry = entry;
      this.availableEntry = availableEntry;
      this.identifier=identifier;
      this.normalizedLabel=RegistrySearchText.normalize(getLabel());
      this.normalizedId=RegistrySearchText.normalize(identifier.toString());
      this.addFlags(new ComponentFlag[]{ComponentFlag.SILENT_HOVER});
   }

   void refreshVisibility() {
      this.visible = RegistryRowGeometry.visible(this.screen.registrySetting.containsEntry(this.entry),
         this.availableEntry, !this.availableEntry || RegistrySearchText.matches(
            this.normalizedLabel, this.normalizedId, this.screen.normalizedSearch()));
   }

   @Override
   public void update(double mouseX, double mouseY) {
      // The list panel refreshes every row before layout, not during the draw traversal.
   }

   @Override
   public boolean isMouseOver(double x, double y) {
      return RegistryRowGeometry.hit(this.visible, x, y, this.panel.getX(), this.panel.getWidth(),
         this.panel.getY() + this.yOffset, this.getHeight(),
         this.panel.getY() + this.panel.getHeaderHeight(), this.panel.getY() + this.panel.getVisibleHeight());
   }

   @Override
   public void mouseClicked(double mouseX, double mouseY, int button) {
      if (!this.isMouseOver(mouseX, mouseY) || button != 0) return;
      super.mouseClicked(mouseX, mouseY, button);
      if (this.visible && this.isMouseOver(mouseX, mouseY) && button == 0
         && this.screen.registrySetting.getValue().contains(entry)!=availableEntry
         && (!availableEntry || RegistrySearchText.matches(normalizedLabel,normalizedId,screen.normalizedSearch()))) {
         if (this.availableEntry) {
            this.screen
               .registrySetting
               .addEntry(
                  this.entry
               );
         } else {
            this.screen
               .registrySetting
               .removeEntry(this.entry);
         }
      }
   }

   @Override
   public void render(PoseStack poseStack, double mouseX, double mouseY) {
      if (this.visible) {
         float iconOffset = 0.0F;
         if(iconStack==null) iconStack=createIconStack(identifier,entry);
         if (!iconStack.isEmpty() && iconStack.getItem()!=Items.AIR) {
            GuiDrawUtils.drawItem(
               poseStack,
               this.iconStack,
               this.panel
                     .getX()
                  + (3),
               (int)(
                  this.panel
                           .getY()
                        + this.yOffset
                     + this.getTextYOffset()
                     - 2.0F
               ),
               0.0F
            );
            iconOffset = 2e+01F;
         }

         poseStack.pushPose();
         try {
            poseStack.translate(
               iconOffset,
               1.5F,
               0.0F
            );
            boolean hovered = this.isMouseOver(mouseX, mouseY);
            this.hoverScrollAnimation
               .setTarget(hovered, 500L);
            this.renderClippedLabel(
               poseStack,
               iconOffset
                  + 3.0F,
               mouseX,
               mouseY
            );
         } finally {
            poseStack.popPose();
         }
      }
   }

   @Override
   public int getHeight() {
      return RegistryRowGeometry.height(this.visible, FontRenderer.INSTANCE.getHeight());
   }

   private void renderClippedLabel(PoseStack poseStack, float textOffset, double mouseX, double mouseY) {
      FontRenderer font = FontRenderer.INSTANCE;
      Object identity = font.measurementIdentity();
      if (identity == null || identity != this.measuredFont) {
         this.labelWidth = font.getWidth(this.getLabel());
         this.measuredFont = identity;
      }
      float available = Math.max(0, this.panel.getWidth() - textOffset - 3);
      if (available <= 0) return;
      float overflow = Math.max(0, this.labelWidth - available);
      if (overflow > 0) {
         GuiDrawUtils.flush();
         ScissorStack.pushIntersection((int)(this.panel.getX() + textOffset), this.panel.getY() + this.yOffset,
            (int)available, this.getHeight());
         try {
            poseStack.translate(-overflow * this.hoverScrollAnimation.getValue(), 0, 0);
            super.render(poseStack, mouseX, mouseY);
         } finally {
            try { GuiDrawUtils.flush(); }
            finally { ScissorStack.pop(); }
         }
      } else {
         super.render(poseStack, mouseX, mouseY);
      }
   }

   private static ItemStack createIconStack(Identifier identifier, Object entry) {
      if (entry instanceof EntityType entityType) {
         if (entityType == EntityType.ITEM) {
            return Items.STICK.getDefaultInstance();
         }

         SpawnEggItem spawnEgg = SpawnEggItem.byId(entityType);
         if (spawnEgg != null) {
            return spawnEgg.getDefaultInstance();
         }
      }

      if (entry instanceof Potion potion) {
         Holder potionHolder = BuiltInRegistries.POTION.wrapAsHolder(potion);
         return PotionContents.createItemStack(Items.SPLASH_POTION, potionHolder);
      } else {
         Item item=BuiltInRegistries.ITEM.getValue(identifier);
         return item==null?ItemStack.EMPTY:item.getDefaultInstance();
      }
   }

   private static String createLabel(Identifier identifier) {
      return FontRenderer.capitalizeWords(
         identifier.toShortLanguageKey().replace("_", " ")
      );
   }

}
