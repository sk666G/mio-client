package dev.schizo.client.config;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.ModuleCategory;
import dev.schizo.client.settings.BooleanSetting;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigImportTransactionTest {
   @Test
   void rejectedLateFieldRollsBackAlreadyAppliedSetting() {
      TestModule module = new TestModule("VaultImport");
      JsonObject desired = ConfigJson.parseObject("{\"settings\":{\"Flag\":true},\"drawn\":{}}");
      JsonObject before = module.toJson().getAsJsonObject().deepCopy();
      assertThrows(IllegalArgumentException.class, () -> ConfigImportTransaction.applyModule(module, desired));
      assertEquals(before, module.toJson());
      assertFalse(module.flag.getValue());
   }

   @Test
   void selectedBatchRollsBackAllModulesWhenLaterModuleRejectsValue() {
      TestModule first = new TestModule("VaultFirst");
      TestModule second = new TestModule("VaultSecond");
      JsonObject desired = new JsonObject();
      desired.add(first.getConfigName(), ConfigJson.parseObject("{\"settings\":{\"Flag\":true}}"));
      desired.add(second.getConfigName(), ConfigJson.parseObject("{\"settings\":{\"Flag\":true},\"drawn\":{}}"));
      assertThrows(IllegalArgumentException.class,
         () -> ConfigImportTransaction.applySelectedModules(List.of(first, second), desired));
      assertFalse(first.flag.getValue());
      assertFalse(second.flag.getValue());
      assertTrue(first.isDrawn());
      assertTrue(second.isDrawn());
   }

   @Test
   void validImportChangesOnlyRequestedValues() {
      TestModule module = new TestModule("VaultValid");
      JsonObject desired = ConfigJson.parseObject("{\"settings\":{\"Flag\":true}}");
      JsonObject before = desired.deepCopy();
      ConfigImportTransaction.applyModule(module, desired);
      assertTrue(module.flag.getValue());
      assertTrue(module.isDrawn());
      assertEquals(before, desired);
   }

   private static final class TestModule extends Module {
      private final BooleanSetting flag;

      private TestModule(String name) {
         super(name, "Vault import regression", ModuleCategory.MISC);
         this.flag = this.add(new BooleanSetting("Flag", false));
      }
   }
}
