/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.settings;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.function.Predicate;

public final class NumberSetting<N extends Number> extends Setting<N> implements CyclingTextSetting {
   private String unit = "";

   @Override
   public boolean matchesText(String text) {
      try {
         double currentValue = this.getValue().doubleValue();
         return Double.compare(currentValue, Double.parseDouble(text)) == 0;
      } catch (NumberFormatException invalidNumber) {
         return false;
      }
   }

   public NumberSetting(String name, N defaultValue, N minimumValue, N maximumValue, Predicate<? super N> visibility) {
      super(name, defaultValue, minimumValue, maximumValue, visibility);
   }

   public NumberSetting(String name, N defaultValue, N minimumValue, N maximumValue) {
      super(name, defaultValue, minimumValue, maximumValue);
   }

   @Override
   public void validateForLoad(JsonElement json) {
      if (json == null || !json.isJsonPrimitive()) {
         throw new IllegalArgumentException("Numeric setting must be a JSON primitive");
      }
      BigDecimal value;
      try {
         value = json.getAsBigDecimal();
      } catch (NumberFormatException invalidNumber) {
         throw new IllegalArgumentException("Numeric setting must contain a number", invalidNumber);
      }
      double raw = value.doubleValue();
      if (!Double.isFinite(raw)) {
         throw new IllegalArgumentException("Numeric setting requires a finite value");
      }
      if (this.getValue() instanceof Integer) {
         try {
            value.intValueExact();
         } catch (ArithmeticException invalidInteger) {
            throw new IllegalArgumentException("Integer setting requires an in-range whole number", invalidInteger);
         }
      } else if (this.getValue() instanceof Float && !Float.isFinite(value.floatValue())) {
         throw new IllegalArgumentException("Numeric setting exceeds the float range");
      } else if (!(this.getValue() instanceof Double) && !(this.getValue() instanceof Float)) {
         throw new IllegalArgumentException("Unsupported numeric setting type");
      }
   }

   @Override
   public void fromJson(JsonElement json) {
      if (this.getValue() instanceof Double) {
         this.setNumber(json.getAsDouble());
      } else if (this.getValue() instanceof Integer) {
         // Direct application historically clamps oversized whole numbers. Disk
         // validation separately rejects values outside the integer type.
         BigDecimal value = json.getAsBigDecimal();
         if (value.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Integer setting requires a whole-number value");
         }
         if (this.isNumericBoundsEnabled()) {
            value = value.max(BigDecimal.valueOf(this.getMinimumValue().longValue()))
               .min(BigDecimal.valueOf(this.getMaximumValue().longValue()));
         }
         try {
            this.setNumber(value.intValueExact());
         } catch (ArithmeticException invalidInteger) {
            throw new IllegalArgumentException("Integer setting exceeds the supported range", invalidInteger);
         }
      } else if (this.getValue() instanceof Float) {
         this.setNumber(json.getAsFloat());
      }
   }

   @Override
   public JsonElement toJson() {
      return new JsonPrimitive(this.getValue());
   }

   @Override
   public void setValueFromText(String text) {
      if (this.getValue() instanceof Double) {
         this.setNumber(Double.parseDouble(text));
      } else if (this.getValue() instanceof Integer) {
         this.setNumber(Integer.parseInt(text));
      } else if (this.getValue() instanceof Float) {
         this.setNumber(Float.parseFloat(text));
      }
   }

   public void setNumber(Number number) {
      double raw = number.doubleValue();
      if (!Double.isFinite(raw)) {
         throw new IllegalArgumentException("Numeric setting requires a finite value");
      }
      if (this.getValue() instanceof Integer
         && (raw != Math.rint(raw) || raw < Integer.MIN_VALUE || raw > Integer.MAX_VALUE)) {
         throw new IllegalArgumentException("Integer setting requires an in-range whole-number value");
      }
      if (this.getValue() instanceof Float && !Float.isFinite((float)raw)) {
         throw new IllegalArgumentException("Value exceeds the range of this float setting");
      }
      N converted = this.convertToValueType(number);
      if (!Double.isFinite(converted.doubleValue())) {
         throw new IllegalArgumentException("Value exceeds the range of this numeric setting");
      }
      super.setValue(converted);
   }

   @SuppressWarnings("unchecked")
   private N convertToValueType(Number number) {
      Number converted;
      if (this.getValue() instanceof Double) {
         converted = number.doubleValue();
      } else if (this.getValue() instanceof Integer) {
         converted = (int)number.doubleValue();
      } else if (this.getValue() instanceof Float) {
         converted = number.floatValue();
      } else {
         converted = number.longValue();
      }
      return (N)this.getValue().getClass().cast(converted);
   }

   public String getUnit() {
      return this.unit;
   }

   @Override
   public void parseValue(String text) {
      CyclingTextSetting.super.parseValue(text);
   }

   @Override
   public void setValue(N value) {
      this.setNumber(value);
   }

   public NumberSetting<N> withUnit(String unit) {
      this.unit = unit;
      return this;
   }
}
