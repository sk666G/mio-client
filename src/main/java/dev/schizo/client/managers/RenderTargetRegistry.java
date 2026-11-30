/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.managers;

import dev.schizo.client.ClientAccess;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.function.Supplier;

public final class RenderTargetRegistry implements ClientAccess {
   private static final ObjectArrayList<ScaledTarget> renderTargets = new ObjectArrayList<>();

   private RenderTargetRegistry() {
   }

   public static RenderTarget createRenderTarget(String name) {
      return createRenderTarget(name, 1);
   }

   public static RenderTarget createRenderTarget(String name, int scale) {
      RenderTargetSizing.requireScale(scale);
      Window window = ClientAccess.schizoMinecraft.getWindow();
      RenderTargetSizing sizing = new RenderTargetSizing(scale, window.getWidth(), window.getHeight());
      TextureTarget target = new TextureTarget(name, sizing.width(), sizing.height(), true);
      renderTargets.add(new ScaledTarget(target, sizing));
      return target;
   }

   public static Supplier<RenderTarget> createLazyRenderTarget(String name) {
      return createLazyRenderTarget(name, 1);
   }

   public static Supplier<RenderTarget> createLazyRenderTarget(String name, int scale) {
      RenderTargetSizing.requireScale(scale);
      return new Supplier<>() {
         private volatile RenderTarget cachedTarget;

         @Override
         public RenderTarget get() {
            RenderTarget target = this.cachedTarget;
            if (target != null) {
               return target;
            }

            synchronized (this) {
               target = this.cachedTarget;
               if (target == null) {
                  // Assign only after successful creation so an early call can retry once the window exists.
                  target = createRenderTarget(name, scale);
                  this.cachedTarget = target;
               }
               return target;
            }
         }
      };
   }

   public static void resizeRenderTargets(int width, int height) {
      RuntimeException failure = null;
      for (ScaledTarget entry : renderTargets) {
         try {
            entry.sizing().resizeIfNeeded(width, height, entry.target()::resize);
         } catch (RuntimeException resizeFailure) {
            // Try the remaining targets, but preserve failure visibility for the caller.
            if (failure == null) failure = resizeFailure;
            else if (failure != resizeFailure) failure.addSuppressed(resizeFailure);
         }
      }
      if (failure != null) throw failure;
   }

   private record ScaledTarget(RenderTarget target, RenderTargetSizing sizing) {}
}
