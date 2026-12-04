/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.modules.render;


import java.util.function.Predicate;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.events.WorldRenderEvent;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.LocalPlayerTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import dev.schizo.client.render.LineMeshRenderer;
import dev.schizo.client.render.WorldBoxRenderer;
import dev.schizo.client.utils.world.Waypoint;
import dev.schizo.client.managers.WaypointRegistry;
import dev.schizo.client.render.RenderUtils;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.settings.SettingLabelCondition;
import dev.schizo.client.utils.world.WorldUtils;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.settings.BooleanSetting;
import dev.schizo.client.settings.ColorSetting;
import dev.schizo.client.settings.EnumSetting;
import dev.schizo.client.settings.NamedEntry;
import dev.schizo.client.settings.NumberSetting;
import dev.schizo.client.settings.Setting;
import dev.schizo.client.utils.math.MathUtils;

import com.mojang.blaze3d.vertex.PoseStack;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class WaypointsModule extends Module {
   private final Setting<Float> distanceSetting;
   private final Setting<Float> lineWidthSetting;
   private final Setting<Boolean> boxSetting;
   private final Setting<Boolean> beamSetting;
   private final Setting<Boolean> tracersSetting;
   final Setting<Boolean> nameSetting;
   private final Setting<InfoChoice> infoSetting;
   private final Setting<Float> textScaleSetting;
   private final Setting<Boolean> textBackgroundSetting;
   private final Setting<Boolean> eyesAlignSetting;
   private final Setting<Color> colorSetting;
   private final Setting<Color> textSetting;
   private final Setting<Integer> beamAlphaSetting;
   private volatile WaypointRenderWorkload.Snapshot<Waypoint> visibleWaypoints;

   private static final int DISTANCE_UNITS_PER_KILOMETER = 1_000;
   private static final double FAR_WAYPOINT_DISTANCE = 120.0D;
   private static final double FAR_WAYPOINT_RADIUS = 100.0D;
   private static final double WAYPOINT_HALF_SIZE = 0.25D;
   private static final int TEXT_BACKGROUND_ALPHA = 100;

   @Override
   public void onDisable() {
      this.visibleWaypoints = WaypointRenderWorkload.Snapshot.empty();
   }

   @EventHandler
   private void onMinecraftDisconnectEvent(MinecraftDisconnectEvent event) {
      this.visibleWaypoints = WaypointRenderWorkload.Snapshot.empty();
   }

   @EventHandler
   private void onLocalPlayerTickEvent(LocalPlayerTickEvent event) {
      Minecraft minecraft = ClientAccess.schizoMinecraft;
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player == null || level == null) {
         this.visibleWaypoints = WaypointRenderWorkload.Snapshot.empty();
         return;
      }
      // Refresh immediately in a new level, even when its first tick is even.
      if (player.tickCount % 2 == 0 && this.visibleWaypoints.belongsTo(level)) {
         return;
      }

      WaypointRegistry registry = ClientContext.waypointRegistry;
      List<Waypoint> registeredWaypoints = (List<Waypoint>)registry.getRegistry();
      List<Waypoint> invalidWaypoints = new ArrayList<>();
      for (Waypoint waypoint : registeredWaypoints) {
         if (waypoint != null && (waypoint.getServer() == null
            || waypoint.getDimension() == null || waypoint.getName() == null)) {
            invalidWaypoints.add(waypoint);
         }
      }
      for (Waypoint invalidWaypoint : invalidWaypoints) {
         registry.unregisterWaypoint(invalidWaypoint);
      }

      List<Waypoint> nextVisibleWaypoints = new ArrayList<>();
      String currentServer = minecraft.getCurrentServer() == null
         ? null
         : minecraft.getCurrentServer().ip;
      for (Waypoint waypoint : registeredWaypoints) {
         if (waypoint == null || !waypoint.isToggled()) {
            continue;
         }

         String waypointServer = waypoint.getServer();
         if (waypointServer == null) {
            continue;
         }
         boolean serverMatches = currentServer == null
            ? waypointServer.equalsIgnoreCase("singleplayer")
            : waypointServer.equalsIgnoreCase(currentServer);
         if (serverMatches) {
            nextVisibleWaypoints.add(waypoint);
         }
      }

      WaypointRenderWorkload.sortByKey(nextVisibleWaypoints,
         waypoint -> player.distanceToSqr(waypoint.getPosition()));
      this.visibleWaypoints = new WaypointRenderWorkload.Snapshot<>(level, nextVisibleWaypoints);
   }

   public static Vec3 getPositionInCurrentDimension(Waypoint waypoint) {
      return getPositionInDimension(waypoint, WorldUtils.getDimensionId());
   }

   private static Vec3 getPositionInDimension(Waypoint waypoint, String dimension) {
      Vec3 position = waypoint.getPosition();
      double scale = dev.schizo.client.utils.world.DimensionCoordinates.scale(
         waypoint.getDimension(), dimension);
      return Double.isNaN(scale) ? null : position.multiply(scale, 1.0D, scale);
   }

   private Vec3 getRenderPosition(Vec3 cameraPosition, Vec3 waypointPosition) {
      double dx = waypointPosition.x - cameraPosition.x;
      double dz = waypointPosition.z - cameraPosition.z;
      double horizontalDistance = Math.hypot(dx, dz);
      if (horizontalDistance < FAR_WAYPOINT_DISTANCE) {
         return waypointPosition;
      }

      double distanceScale = FAR_WAYPOINT_RADIUS / horizontalDistance;
      double x = cameraPosition.x + dx * distanceScale;
      double y = Mth.lerp(distanceScale, cameraPosition.y, waypointPosition.y);
      double z = cameraPosition.z + dz * distanceScale;
      return new Vec3(x, y, z);
   }

   private void renderWaypoint(PoseStack poseStack, Vec3 cameraPosition, Waypoint waypoint, String dimension) {
      Vec3 waypointPosition = getPositionInDimension(waypoint, dimension);
      if (waypointPosition == null) {
         return;
      }

      float maximumDistance = this.distanceSetting.getValue();
      if (!this.distanceSetting.isAtMaximum()) {
         double maximumBlocks = maximumDistance * DISTANCE_UNITS_PER_KILOMETER;
         if (waypointPosition.distanceToSqr(cameraPosition) > maximumBlocks * maximumBlocks) {
            return;
         }
      }

      Vec3 renderPosition = this.getRenderPosition(cameraPosition, waypointPosition);
      if (this.beamSetting.getValue()) {
         AABB beamBounds = around(renderPosition, WAYPOINT_HALF_SIZE);
         double worldTop = WorldUtils.getTopY();
         LevelReader world = ClientAccess.schizoMinecraft.level;
         beamBounds = beamBounds.setMaxY(worldTop).setMinY(world.getMinY());
         Color beamColor = this.colorSetting.getValue();
         int beamAlpha = this.beamAlphaSetting.getValue();
         WorldBoxRenderer.fillBox(poseStack, beamBounds, ColorUtils.withAlpha(beamColor, beamAlpha));
      }

      if (this.boxSetting.getValue()) {
         AABB box = around(waypointPosition, WAYPOINT_HALF_SIZE);
         Color color = this.colorSetting.getValue();
         float lineWidth = this.lineWidthSetting.getValue();
         WorldBoxRenderer.outlineBox(poseStack, box, color, lineWidth);
      }

      if (this.tracersSetting.getValue()) {
         LineMeshRenderer.addTracer(renderPosition, this.colorSetting.getValue());
      }

      if (this.nameSetting.getValue()) {
         this.renderWaypointName(poseStack, cameraPosition, renderPosition, waypointPosition, waypoint);
      }
   }

   private void renderWaypointName(
      PoseStack poseStack, Vec3 cameraPosition, Vec3 renderPosition,
      Vec3 waypointPosition, Waypoint waypoint
   ) {
      if (this.eyesAlignSetting.getValue()) {
         renderPosition = renderPosition.with(Axis.Y, cameraPosition.y);
      }

      String label = waypoint.getName() + " "
         + (this.infoSetting.getValue()).formatInfo(waypointPosition);
      double textScale = MathUtils.getDistanceScale(
         cameraPosition, renderPosition, this.textScaleSetting.getValue()
      );
      float textWidth = FontRenderer.INSTANCE.getWidth(label);

      if (this.textBackgroundSetting.getValue()) {
         float textHeight = FontRenderer.INSTANCE.getHeight() + 1.0F;
         RenderUtils.INSTANCE.drawWorldRect(
            poseStack, renderPosition, -0.03F, (float)WAYPOINT_HALF_SIZE,
            -textWidth, textHeight, textScale, new Color(0, 0, 0, TEXT_BACKGROUND_ALPHA)
         );
      }

      RenderUtils.INSTANCE.drawWorldText(
         poseStack, label, renderPosition, 0.0F, 0.23F, -textWidth / 2.0F,
         0.0F, textScale, this.textSetting.getValue(), true
      );
   }

   private static AABB around(Vec3 position, double halfSize) {
      return new AABB(
         position.x - halfSize,
         position.y - halfSize,
         position.z - halfSize,
         position.x + halfSize,
         position.y + halfSize,
         position.z + halfSize
      );
   }

   @EventHandler
   private void onWorldRender(WorldRenderEvent.Main event) {
      if (ClientAccess.schizoMinecraft.options.hideGui) {
         return;
      }

      Minecraft minecraft = ClientAccess.schizoMinecraft;
      if (minecraft.player == null || minecraft.level == null) return;
      List<Waypoint> visibleWaypoints = this.visibleWaypoints.entriesFor(minecraft.level);
      if (visibleWaypoints.isEmpty()) return;
      String dimension = WorldUtils.getDimensionId();
      PoseStack poseStack = event.getPoseStack();
      Vec3 cameraPosition = minecraft.gameRenderer.getMainCamera().position();
      LineMeshRenderer.begin(event, this.lineWidthSetting.getValue());
      for (Waypoint waypoint : visibleWaypoints) {
         if (waypoint != null && waypoint.getDimension() != null
            && waypoint.getName() != null && waypoint.getServer() != null) {
            this.renderWaypoint(poseStack, cameraPosition, waypoint, dimension);
         }
      }
      LineMeshRenderer.draw();
   }

   public WaypointsModule() {
      super("Waypoints", "Renders certain places you mark using ;waypoints.", ModuleCategory.RENDER, new String[0]);
      this.distanceSetting = this.add(new NumberSetting<>("Distance", 101.0F, 0.1F, 101.0F).withUnit("k"));
      this.lineWidthSetting = this.add(new NumberSetting<>("LineWidth", 1.0F, 0.1F, 3.0F));
      this.boxSetting = this.add(new BooleanSetting("Box", true));
      this.beamSetting = this.add(new BooleanSetting("Beam", false));
      this.tracersSetting = this.add(new BooleanSetting("Tracers", false));
      this.nameSetting = this.add(new BooleanSetting("Name", true));
      Predicate<Object> infoVisibility = ignored -> this.nameSetting.getValue();
      this.infoSetting = this.add(new EnumSetting<>("Info", WaypointsModule.InfoChoice.NONE, infoVisibility));
      this.textScaleSetting = this.add(new NumberSetting<>("TextScale", 1.0F, 0.5F, 3.0F, (ignored -> this.nameSetting.getValue())));
      this.textBackgroundSetting = this.add(new BooleanSetting("TextBackground", true, (ignored -> this.nameSetting.getValue())));
      this.eyesAlignSetting = this.add(new BooleanSetting("EyesAlign", false).dependsOn(this.nameSetting));
      this.colorSetting = this.add(new ColorSetting("Color", new Color(-457336321, true)));
      this.textSetting = this.add(new ColorSetting("Text", new Color(-1, true)));
      this.beamAlphaSetting = this.add(new NumberSetting<>("BeamAlpha", 40, 0, 255));
      this.visibleWaypoints = WaypointRenderWorkload.Snapshot.empty();
      Setting<Float> distanceSettingForLabel = this.distanceSetting;

      SettingLabelCondition unlimitedBoundary = SettingLabelCondition.MAX;
      distanceSettingForLabel.setBoundaryLabel("Unlimited", unlimitedBoundary);

      this.setDrawn(false);
   }

   private enum InfoChoice implements NamedEntry {
      NONE("None"),
      COORDS("Coords") {
         @Override
         public String formatInfo(Vec3 position) {
            if (dev.schizo.client.utils.CoordinatePrivacy.isEnabled()) return "Coordinates hidden";
            Locale locale = Locale.US;
            return String.format(locale, "X: %.1f, Y: %.1f, Z: %.1f", position.x(), position.y(), position.z());
         }
      },
      DISTANCE("Distance") {
         @Override
         public String formatInfo(Vec3 position) {
            return String.format("%.1fm", position.distanceTo(ClientAccess.schizoMinecraft.player.position()));
         }
      };

      private final String displayName;

      @Override
      public String getName() {
         return this.displayName;
      }

      InfoChoice(String displayName) {
         this.displayName = displayName;
      }

      public String formatInfo(Vec3 position) {
         return "";
      }

   }
}
