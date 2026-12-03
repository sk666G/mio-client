package dev.schizo.client.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LegacyBrandingUiTest {
   @Test void preservesLegacyRedColorsIncludingPartialAndCustomPalettes() {
      var input = JsonParser.parseString("""
         {"key":344,"settings":{
            "Palette":"Custom",
            "Color":{"rgba":[194,16,37,238],"sync":false,"rainbow":false},
            "BgColor":{"rgba":[8,8,12,240],"sync":false,"rainbow":false},
            "BgButton":{"rgba":[34,17,23,236],"sync":false,"rainbow":false},
            "BgEnabled":{"rgba":[122,10,29,238],"sync":false,"rainbow":false},
            "Tint":{"rgba":[42,3,12,118],"sync":false,"rainbow":false},
            "GradientColor":{"rgba":[196,12,36,218],"sync":false,"rainbow":false}
         }}
         """);
      var before = input.deepCopy();
      assertEquals(before, LegacyBranding.migrateModule("UI", input));
      assertEquals(before, input);
      var partial = JsonParser.parseString("""
         {"settings":{"Color":{"rgba":[194,16,37,238],"sync":true,"rainbow":false}}}
         """);
      assertEquals(partial.deepCopy(), LegacyBranding.migrateModule("UI", partial));
   }

   @Test void preservesMalformedUiFieldsForNormalSettingValidation() {
      var input = JsonParser.parseString("""
         {"settings":{"Color":{"rgba":[{},16,37,238],"sync":false,"rainbow":false}}}
         """);
      assertEquals(input.deepCopy(), LegacyBranding.migrateModule("UI", input));
   }
}
