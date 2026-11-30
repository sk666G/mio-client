package dev.schizo.client.managers;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModulePreferencesDocumentTest {
   @Test
   void acceptsExistingVersionAndRequiredArrays() {
      var document = JsonParser.parseString("{\"version\":1.0,\"favorites\":[],\"recent\":[]}");
      assertSame(document, ModulePreferencesRegistry.requirePreferenceDocument(document));
   }

   @Test
   void rejectsUnsupportedAndMalformedDocumentsRatherThanSilentlyIgnoringThem() {
      for (String json : new String[] {
         "null", "[]", "{}", "{\"version\":2,\"favorites\":[],\"recent\":[]}",
         "{\"version\":1.00000000000000000001,\"favorites\":[],\"recent\":[]}",
         "{\"version\":\"1\",\"favorites\":[],\"recent\":[]}",
         "{\"version\":1,\"favorites\":[],\"recent\":{}}"
      }) {
         assertThrows(IllegalArgumentException.class,
            () -> ModulePreferencesRegistry.requirePreferenceDocument(JsonParser.parseString(json)), json);
      }
   }
}
