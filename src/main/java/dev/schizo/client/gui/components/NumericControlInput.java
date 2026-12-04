package dev.schizo.client.gui.components;

/** Pure numeric input policy for legacy and docked slider controls. */
final class NumericControlInput {
   private NumericControlInput() {}
   private static final java.util.regex.Pattern DECIMAL_DRAFT =
      java.util.regex.Pattern.compile("[+-]?(?:[0-9]*(?:\\.[0-9]*)?)(?:[eE][+-]?[0-9]*)?");

   /** Accept editable decimal prefixes, normalize comma input and reject invalid paste atomically. */
   static boolean insertDraft(LegacyTextDraft draft, String input) {
      if (input == null || input.isEmpty() || input.length() > 48) return false;
      String normalized = input.replace(',', '.');
      String text = draft.text();
      if (text.length() - (draft.selectionEnd() - draft.selectionStart()) + normalized.length() > 48) return false;
      String candidate = text.substring(0, draft.selectionStart()) + normalized + text.substring(draft.selectionEnd());
      if (!DECIMAL_DRAFT.matcher(candidate).matches()) return false;
      draft.insert(normalized);
      return true;
   }

   /** Use the stored type's shortest round-tripping decimal representation. */
   static String display(Number value) {
      return value.toString();
   }

   /**
    * Exact numeric values keep priority. Descriptive boundary labels (such as
    * Unlimited) share space with the name, just like dropdown values.
    */
   static float valueBudget(float width, float nameWidth, boolean boundaryLabel) {
      if (!Float.isFinite(width) || width <= 0F) return 0F;
      return boundaryLabel ? EnumDropdownGeometry.valueBudget(width, nameWidth) : width;
   }

   /** Reserve the value's measured width before fitting the setting name. */
   static float labelWidth(float width, float valueWidth) {
      if (!Float.isFinite(width) || !Float.isFinite(valueWidth) || width <= 0 || valueWidth < 0) return 0F;
      return Math.max(0F, width - valueWidth - (valueWidth > 0F ? 4F : 0F));
   }

   static Double parse(String input,double min,double max,boolean whole) {
      if(input == null || !validRange(min,max)) return null;
      try {
         // Parse whole-number settings exactly, before a binary floating-point conversion
         // can round a fractional decimal into an apparently valid integer.
         double value = whole ? new java.math.BigDecimal(input.strip()).intValueExact()
            : Double.parseDouble(input.strip());
         if(!Double.isFinite(value)||value<min||value>max||whole&&value!=Math.rint(value)) return null;
         return value;
      } catch(NumberFormatException | ArithmeticException invalid) {return null;}
   }

   /** Validate float input after conversion to its actual storage precision. */
   static Double parseForStorage(String input, Number min, Number max, Number current) {
      if (!(current instanceof Float)) return parse(input, min.doubleValue(), max.doubleValue(), current instanceof Integer);
      if (input == null || !validRange(min.doubleValue(), max.doubleValue())) return null;
      try {
         float value = Float.parseFloat(input.strip());
         if (!Float.isFinite(value) || value < min.doubleValue() || value > max.doubleValue()) return null;
         return (double)value;
      } catch (NumberFormatException invalid) {
         return null;
      }
   }

   static double slider(double pointer,double left,double width,double min,double max,boolean whole) {
      if(!Double.isFinite(pointer)||!Double.isFinite(left)||!Double.isFinite(width)||width<=0
         ||!validRange(min,max)||max<=min||!Double.isFinite(max-min)) return Double.NaN;
      double fraction=Math.max(0,Math.min(1,(pointer-left)/width));
      double value=fraction==0?min:fraction==1?max:min+fraction*(max-min);
      if(whole) {
         double lower=Math.ceil(min),upper=Math.floor(max);
         if(lower>upper) return Double.NaN;
         return Math.max(lower,Math.min(upper,Math.floor(value+0.5D)));
      }
      if (fraction > 0 && fraction < 1) {
         // Keep familiar tenths for ordinary ranges; smaller ranges need a finer step.
         double range = max - min;
         double factor = range >= 1D ? 10D : Math.pow(10D, 1D - Math.floor(Math.log10(range)));
         double scaled = value * factor;
         // If scaling overflows or would saturate Math.round, retain the interpolated value.
         if (Double.isFinite(factor) && Double.isFinite(scaled) && Math.abs(scaled) < (double)Long.MAX_VALUE) {
            value = Math.round(scaled) / factor;
         }
      }
      return Math.max(min,Math.min(max,value));
   }

   static double keyboardStep(double value, double min, double max, boolean whole, boolean increase) {
      if (!validRange(min, max) || !Double.isFinite(value)) return Double.NaN;
      double lower = whole ? Math.ceil(min) : min;
      double upper = whole ? Math.floor(max) : max;
      if (lower > upper) return Double.NaN;
      double step = whole ? 1 : (upper - lower) / 100;
      if (!Double.isFinite(step)) return Double.NaN;
      double current = whole ? Math.rint(value) : value;
      return Math.max(lower, Math.min(upper, current + (increase ? step : -step)));
   }

   /** A keyboard step must advance by at least one representable storage value when possible. */
   static double keyboardStepForStorage(Number value, Number min, Number max, boolean increase) {
      double lower = min.doubleValue(), upper = max.doubleValue();
      double current = value.doubleValue();
      double next = keyboardStep(current, lower, upper, value instanceof Integer, increase);
      if (!Double.isFinite(next)) return next;
      if (value instanceof Float stored) {
         float candidate = (float)next;
         if (candidate == stored && (increase ? current < upper : current > lower)) {
            candidate = increase ? Math.nextUp(stored) : Math.nextDown(stored);
         }
         return Math.max(lower, Math.min(upper, candidate));
      }
      if (value instanceof Double && next == current && (increase ? current < upper : current > lower)) {
         return Math.max(lower, Math.min(upper, increase ? Math.nextUp(current) : Math.nextDown(current)));
      }
      return next;
   }

   /** Compare after conversion to the setting's storage type to avoid redundant float writes. */
   static boolean changesValue(double proposed, Number current) {
      if (!Double.isFinite(proposed)) return false;
      if (current instanceof Float value) return Float.compare((float)proposed, value) != 0;
      return Double.compare(proposed, current.doubleValue()) != 0;
   }

   private static boolean validRange(double min,double max) {
      return Double.isFinite(min)&&Double.isFinite(max)&&min<=max;
   }
}
