package dev.schizo.client.gui.screens;

import com.google.gson.JsonObject;
import dev.schizo.client.ClientContext;
import dev.schizo.client.ClientAccess;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class HudLayoutPreviewScreen extends Screen {
   private final JsonObject layout;
   private HudEditorScreen.LayoutPreview preview;
   private boolean attempted;
   private StudioViewportLayouts.HudPreview geometry;
   private String status = "Preview HUD layout";

   public HudLayoutPreviewScreen(JsonObject layout) {
      super(Component.literal("HUD layout preview"));
      this.layout = layout.deepCopy();
   }

   @Override
   protected void init() {
      if (!this.attempted) {
         this.attempted = true;
         try {
            this.preview = ClientContext.getHudEditor().beginLayoutPreview(this.layout);
         } catch (IllegalArgumentException invalidLayout) {
            this.status=invalidLayout.getSuppressed().length==0?"Invalid HUD layout.":"Invalid layout; rollback incomplete.";
            if(invalidLayout.getSuppressed().length>0) ClientAccess.logger.warn("HUD preview rollback failed",invalidLayout);
         } catch(RuntimeException failure) {
            this.status="Preview failed; inspect HUD layout.";
            ClientAccess.logger.warn("HUD preview failed",failure);
         }
      }
      geometry=StudioViewportLayouts.hudPreview(width,height);
      if(!geometry.compact()) {
         Button keep=addRenderableWidget(new StudioButton(geometry.left(),geometry.buttonY(),geometry.buttonWidth(),20,
            Component.literal("Keep layout"),button->{
            boolean committed=preview.commit();
            if(committed) minecraft.setScreen(null);
            else {
               // A rejected draft is terminal. Do not revive Keep on resize.
               preview=null;
               status="Another layout replaced this preview. Close to continue.";
               button.active=false;
            }
         }).help("Commit the reviewed HUD layout."));
         keep.active=preview!=null;
      }
      int cancelX=geometry.compact()?geometry.left():width/2+2;
      addRenderableWidget(new StudioButton(cancelX,geometry.buttonY(),geometry.buttonWidth(),20,
         Component.literal("Cancel"),button->onClose()).help("Discard the preview and restore the previous layout."));
   }

   @Override
   public void removed() {
      try {
         if (this.preview != null) this.preview.cancel();
      } finally {
         super.removed();
      }
   }

   @Override
   public void renderBackground(GuiGraphics graphics, int x, int y, float partialTick) {
      // A layout preview needs the actual HUD to remain visible, without the menu blur.
   }

   @Override
   public void render(GuiGraphics graphics, int x, int y, float partialTick) {
      int left=geometry.surfaceLeft(), right=geometry.surfaceRight(width);
      StudioScreenTheme theme=StudioScreenTheme.current();
      graphics.fill(left,0,right,geometry.stripBottom(),theme.panel());
      graphics.fill(left,0,right,Math.min(2,geometry.stripBottom()),theme.accent());
      if(geometry.buttonY()>=font.lineHeight+8) {
         String message=geometry.compact()?"Resize to keep layout | Cancel to exit":status;
         String fitted=font.plainSubstrByWidth(message,Math.max(0,right-left-16));
         graphics.drawString(font,fitted,left+(right-left-font.width(fitted))/2,8,0xffffffff);
      }
      super.render(graphics, x, y, partialTick);
   }

   @Override
   public boolean isPauseScreen() { return false; }
}
