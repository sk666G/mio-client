/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.schizo.client.bootstrap.MixinModuleRegistry;
import dev.schizo.client.modules.misc.ExtraScreenshotModule;
import java.io.File;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screenshot.class)
public class ScreenshotMixin {
   private static ExtraScreenshotModule extraScreenshotModule() {
      return MixinModuleRegistry.getModule(ExtraScreenshotModule.class);
   }

   // Mojang leaves the screenshot save lambda unnamed.
   @Inject(method = "method_22691(Lcom/mojang/blaze3d/platform/NativeImage;Ljava/io/File;Ljava/util/function/Consumer;)V", at = @At("HEAD"), cancellable = true)
   private static void processExtraScreenshot(
      NativeImage image, File directory, Consumer messageConsumer, CallbackInfo callback
   ) {
      if (extraScreenshotModule().isToggled()) {
         boolean deleteRequested = extraScreenshotModule().shouldDeleteFile();
         if (extraScreenshotModule().processScreenshotBeforeVanilla(image, deleteRequested)) {
            callback.cancel();
            image.close();
         }
      }
   }
}
