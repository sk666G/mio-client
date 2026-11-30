package dev.schizo.client.settings;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class BooleanSettingJsonTest {
   @Test
   void rejectsInvalidValuesBeforeChangingStateOrInvokingCallback() {
      BooleanSetting setting = new BooleanSetting("Flag", true);
      AtomicInteger callbacks = new AtomicInteger();
      setting.setChangeCallback(callbacks::incrementAndGet);
      for (var invalid : new com.google.gson.JsonElement[] {
         new JsonPrimitive("not-a-boolean"), new JsonPrimitive(1), JsonNull.INSTANCE
      }) {
         assertThrows(IllegalArgumentException.class, () -> setting.fromJson(invalid));
         assertTrue(setting.getValue());
         assertEquals(0, callbacks.get());
      }
      setting.fromJson(new JsonPrimitive("FaLsE"));
      assertFalse(setting.getValue());
      assertEquals(1, callbacks.get());
      setting.fromJson(new JsonPrimitive(true));
      assertTrue(setting.getValue());
   }
}
