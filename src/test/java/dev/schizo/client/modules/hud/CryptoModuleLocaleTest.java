package dev.schizo.client.modules.hud;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class CryptoModuleLocaleTest {
   @Test
   void priceUpdatesWorkWithCommaDecimalLocale() throws Exception {
      Locale previous = Locale.getDefault(Locale.Category.FORMAT);
      try {
         Locale.setDefault(Locale.Category.FORMAT, Locale.FRANCE);
         CryptoModule module = new CryptoModule();
         Method update = CryptoModule.class.getDeclaredMethod("updateQuotedPrice", float.class);
         update.setAccessible(true);
         assertDoesNotThrow(() -> update.invoke(module, 12.5F));
         assertDoesNotThrow(() -> update.invoke(module, 13.25F));
         Field price = CryptoModule.class.getDeclaredField("formattedPrice");
         price.setAccessible(true);
         assertEquals("13.25", price.get(module));
      } finally {
         Locale.setDefault(Locale.Category.FORMAT, previous);
      }
   }

   @Test
   void invalidQuotesAreNotPresentedAsPrices() throws Exception {
      CryptoModule module = new CryptoModule();
      Method update = CryptoModule.class.getDeclaredMethod("updateQuotedPrice", float.class);
      update.setAccessible(true);
      Field price = CryptoModule.class.getDeclaredField("formattedPrice");
      price.setAccessible(true);
      for (float invalid : new float[] {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1.0F}) {
         update.invoke(module, invalid);
         assertEquals("UNKNOWN", price.get(module));
      }
      update.invoke(module, 1.0F);
      assertEquals("1.00", price.get(module));
   }
}
