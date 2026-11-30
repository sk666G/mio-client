package dev.schizo.client.gui.components;

import java.awt.Color;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorPickerInputTest {
   @Test void hexRoundTripsExactlyUsingArgbConvention() {
      Color value = new Color(0x12, 0x34, 0x56, 0x78);
      assertEquals("#78123456", ColorPickerInput.format(value, false));
      assertEquals(value, ColorPickerInput.parse("#78123456", 255, false));
      assertEquals("#123456", ColorPickerInput.format(value, true));
      assertEquals(new Color(0x12, 0x34, 0x56), ColorPickerInput.parse("#78123456", 0, true));
   }

   @Test void rgbShorthandAndSixDigitsPreserveExistingAlpha() {
      assertEquals(new Color(255, 0, 0, 60), ColorPickerInput.parse("#F00", 60, false));
      assertEquals(new Color(255, 0, 0, 60), ColorPickerInput.parse("ff0000", 60, false));
      assertEquals(new Color(255, 0, 0, 255), ColorPickerInput.parse("#F00", 60, true));
      assertEquals(new Color(255, 0, 0, 0), ColorPickerInput.parse("#00FF0000", 60, false));
   }

   @Test void invalidTextCannotBecomeAColor() {
      for (String invalid : new String[]{"", "#", "#12", "#12XYZ4", "0xFF0000", "#-12345", "#123456789"}) {
         assertNull(ColorPickerInput.parse(invalid, 255, false));
      }
      assertNull(ColorPickerInput.parse(null, 255, false));
   }

   @Test void dragMappingIsClampedAndRejectsInvalidCoordinates() {
      assertEquals(0F, ColorPickerInput.fraction(4, 5, 101));
      assertEquals(0.5F, ColorPickerInput.fraction(55, 5, 101));
      assertEquals(1F, ColorPickerInput.fraction(105, 5, 101));
      assertEquals(1F, ColorPickerInput.fraction(999, 5, 101));
      assertTrue(Float.isNaN(ColorPickerInput.fraction(Double.NaN, 5, 101)));
      assertTrue(Float.isNaN(ColorPickerInput.fraction(10, 5, 0)));
   }
}
