/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.settings;

import dev.schizo.client.utils.math.MathConstants;
import dev.schizo.client.ClientContext;
import dev.schizo.client.render.ColorUtils;
import dev.schizo.client.config.ColorJsonConverter;
import dev.schizo.client.managers.ModuleRegistry;
import dev.schizo.client.modules.client.ColorsModule;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.awt.Color;
import java.util.function.Predicate;
import java.util.Objects;

public final class ColorSetting extends Setting<Color> {
   private static ColorsModule colorsModule;
   private final ColorJsonConverter colorCodec = new ColorJsonConverter();
   private boolean rainbow;
   private boolean synced;

   public ColorSetting(String name, Color defaultColor, Predicate<? super Color> visibility) {
      super(name, defaultColor, visibility);
   }

   public ColorSetting(String name, Color defaultColor) {
      super(name, defaultColor);
   }
   @Override
   public Color getValue() {
      return this.getColor();
   }

   public void setRainbow(boolean rainbow) {
      this.rainbow = rainbow;
   }

   /** Configured local rainbow mode, independent of inherited theme presentation. */
   public boolean isStoredRainbow() {
      return this.rainbow;
   }

   public boolean isRainbow() {
      if (this == colorsModule.themeColorSetting) {
         return this.rainbow;
      }

      if (!this.rainbow) {
         if (this.isSynced()) {
            ColorSetting themeSetting = (ColorSetting)colorsModule.themeColorSetting;

            if (themeSetting.isRainbow()) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   public boolean isThemeColor() {
      return this == colorsModule.themeColorSetting;
   }

   public void setColor(Color color) {
      if (this.opaqueColor) {
         super.setValue(new Color(color.hashCode(), false));
      } else {
         super.setValue(color);
      }
   }

   @Override
   public void validateForLoad(JsonElement json) {
      if (json == null) {
         throw new IllegalArgumentException("Color setting is missing");
      }
      if (json.isJsonArray()) {
         this.colorCodec.fromJson(json);
         return;
      }
      if (!(json instanceof JsonObject object)) {
         throw new IllegalArgumentException("Color setting must be an RGBA array or object");
      }
      JsonElement rgba = object.get("rgba");
      if (rgba == null) {
         throw new IllegalArgumentException("Color setting must contain an RGBA value");
      }
      this.colorCodec.fromJson(rgba);
      JsonElement rainbow = object.get("rainbow");
      JsonElement sync = object.get("sync");
      if (rainbow == null || !rainbow.isJsonPrimitive() || !rainbow.getAsJsonPrimitive().isBoolean()
         || sync == null || !sync.isJsonPrimitive() || !sync.getAsJsonPrimitive().isBoolean()) {
         throw new IllegalArgumentException("Color setting rainbow and sync values must be booleans");
      }
   }

   @Override
   public void fromJson(JsonElement json) {
      if (json.isJsonArray()) {
         ColorJsonConverter codec = this.colorCodec;
         this.setColor(codec.fromJson(json));
      } else {
         JsonObject object = json.getAsJsonObject();
         ColorJsonConverter codec = this.colorCodec;
         JsonElement rgba = object.get("rgba");
         Color color = codec.fromJson(rgba);
         boolean rainbow = JsonBoolean.read(object.get("rainbow"));
         boolean synced = JsonBoolean.read(object.get("sync"));
         this.setColor(color);
         this.setRainbow(rainbow);
         this.setSynced(synced);
      }
   }

   @Override
   public JsonElement toJson() {
      JsonObject json = new JsonObject();
      ColorJsonConverter codec = this.colorCodec;
      // Persist the configured value and mode, not a time-dependent rendered sample.
      json.add("rgba", codec.toJson(this.getStoredColor()));
      json.addProperty("rainbow", this.rainbow);
      json.addProperty("sync", this.isSynced());
      return json;
   }

   public Color applyRainbow(Color color, int phaseOffset) {
      int red = color.getRed();

      int green = color.getGreen();

      int blue = color.getBlue();
      float[] hsb = Color.RGBtoHSB(red, green, blue, null);
      float rainbowPeriodFactor = MathConstants.FULL_TURN_DEGREES;
      ColorsModule colorsSnapshot = colorsModule;

      int rainbowPeriod = (int)(rainbowPeriodFactor * colorsSnapshot.getRainbowPeriod());
      float saturation = hsb[1];

      float brightness = hsb[2];

      return ColorUtils.rainbow(
         rainbowPeriod, phaseOffset, saturation, brightness, color.getAlpha()
      );
   }

   /** Configured color before sync or rainbow presentation is applied. */
   public Color getStoredColor() {
      return super.getValue();
   }

   public Color getColor() {
      Color color = super.getValue();
      if (this.synced) {
         Setting<Color> themeSetting = colorsModule.themeColorSetting;
         Color themeColor = themeSetting.getValue();

         return ColorUtils.withAlpha(themeColor, color.getAlpha());
      } else if (this.rainbow) {
         return this.applyRainbow(color, 0);
      } else {
         return color;
      }
   }

   public boolean isSynced() {
      return colorsModule != null
            && this == colorsModule.themeColorSetting
         ? false
         : this.synced;
   }

   public void setSynced(boolean synced) {
      if (colorsModule == null
         || this != colorsModule.themeColorSetting) {
         this.synced = synced;
      }
   }

   @Override
   public void parseValue(String text) {
      try {
         Color parsedColor = ColorUtils.parseHexColor(text);
         this.setColor(parsedColor);
      } catch (Throwable failure) {
      }
   }

   @Override
   public void setValue(Color value) {
      this.setColor(value);
   }

   public static void bindModuleRegistry(ModuleRegistry registry) {
      colorsModule = (ColorsModule)Objects.requireNonNull(
         registry.getModule(ColorsModule.class),
         "Required module is not registered: ColorsModule"
      );
   }
}
