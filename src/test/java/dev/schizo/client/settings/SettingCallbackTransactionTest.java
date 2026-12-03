package dev.schizo.client.settings;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SettingCallbackTransactionTest {
   @Test
   void committedSettingValueIsVolatileForNetworkThreadReaders() throws Exception {
      var value = Setting.class.getDeclaredField("value");
      assertTrue(java.lang.reflect.Modifier.isVolatile(value.getModifiers()));
   }

   @Test
   void failedCallbackRestoresCommittedStagedAndPreviousValues() {
      BooleanSetting setting = new BooleanSetting("Toggle", false);
      AtomicInteger callbacks = new AtomicInteger();
      setting.setChangeCallback(() -> {
         callbacks.incrementAndGet();
         throw new IllegalStateException("callback failure");
      });

      assertThrows(IllegalStateException.class, () -> setting.setValue(true));

      assertFalse(setting.getValue());
      assertFalse(setting.getStagedValue());
      assertFalse(setting.getPreviousValue());
      assertEquals(1, callbacks.get());
   }

   @Test
   void successfulCallbackCommitsNormally() {
      BooleanSetting setting = new BooleanSetting("Toggle", false);
      AtomicInteger callbacks = new AtomicInteger();
      setting.setChangeCallback(callbacks::incrementAndGet);

      setting.setValue(true);

      assertTrue(setting.getValue());
      assertTrue(setting.getStagedValue());
      assertTrue(setting.getPreviousValue());
      assertEquals(1, callbacks.get());
   }

   @Test
   void sameEffectiveValueReflectedByLinkedSettingsDoesNotRecurse() {
      var minimum = new NumberSetting<>("Min", 0.0F, 0.0F, 128.0F);
      var maximum = new NumberSetting<>("Max", 8.0F, 8.0F, 256.0F);
      AtomicInteger minCallbacks = new AtomicInteger();
      AtomicInteger maxCallbacks = new AtomicInteger();
      minimum.setChangeCallback(() -> {
         minCallbacks.incrementAndGet();
         maximum.setValue(minimum.getValue());
      });
      maximum.setChangeCallback(() -> {
         maxCallbacks.incrementAndGet();
         minimum.setValue(maximum.getValue());
      });

      minimum.setValue(32.0F);

      assertEquals(32.0F, minimum.getValue().floatValue());
      assertEquals(32.0F, maximum.getValue().floatValue());
      assertEquals(32.0F, minimum.getPreviousValue().floatValue());
      assertEquals(1, minCallbacks.get());
      assertEquals(1, maxCallbacks.get());

      // Top-level reference-change notifications remain supported.
      minimum.setValue(32.0F);
      assertEquals(2, minCallbacks.get());
      assertEquals(2, maxCallbacks.get());
   }

   @Test
   void conflictingLinkedSettingUpdateFailsAndRollsBackInsteadOfOverflowing() {
      var first = new NumberSetting<>("First", 0.0F, 0.0F, 100.0F);
      var second = new NumberSetting<>("Second", 0.0F, 0.0F, 100.0F);
      first.setChangeCallback(() -> second.setValue(first.getValue()));
      second.setChangeCallback(() -> first.setValue(second.getValue() + 1.0F));

      assertThrows(IllegalStateException.class, () -> first.setValue(10.0F));
      assertEquals(0.0F, first.getValue().floatValue());
      assertEquals(0.0F, first.getStagedValue().floatValue());
      assertEquals(0.0F, first.getPreviousValue().floatValue());
      assertEquals(0.0F, second.getValue().floatValue());
      assertEquals(0.0F, second.getStagedValue().floatValue());
      assertEquals(0.0F, second.getPreviousValue().floatValue());

      second.setChangeCallback(() -> {});
      first.setValue(20.0F);
      assertEquals(20.0F, first.getValue().floatValue());
      assertEquals(20.0F, second.getValue().floatValue());
   }

   @Test
   void clampedReflectionOfCurrentValueIsHarmless() {
      var setting = new NumberSetting<>("Bound", 0.0F, 0.0F, 10.0F);
      AtomicInteger callbacks = new AtomicInteger();
      setting.setChangeCallback(() -> {
         callbacks.incrementAndGet();
         setting.setValue(100.0F);
      });
      setting.setValue(10.0F);
      assertEquals(10.0F, setting.getValue().floatValue());
      assertEquals(10.0F, setting.getStagedValue().floatValue());
      assertEquals(1, callbacks.get());
   }

   @Test
   void momentaryBooleanActionCanResetToLastNotifiedValue() {
      var refresh = new BooleanSetting("Refresh", false);
      AtomicInteger calls = new AtomicInteger();
      refresh.setChangeCallback(() -> {
         calls.incrementAndGet();
         if (refresh.getValue()) {
            refresh.setValue(false);
         }
      });

      refresh.setValue(true);
      assertFalse(refresh.getValue());
      assertFalse(refresh.getStagedValue());
      assertFalse(refresh.getPreviousValue());
      assertEquals(1, calls.get());

      refresh.setValue(true);
      assertFalse(refresh.getValue());
      assertEquals(2, calls.get());
   }
}
