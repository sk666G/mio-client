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
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.events.MinecraftRunTickEvent;
import dev.schizo.client.events.MinecraftDisconnectEvent;
import dev.schizo.client.events.RotationRequestEvent;
import dev.schizo.client.events.bus.EventBus;
import dev.schizo.client.modules.Module;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.thread.BlockableEventLoop;

public final class TaskScheduler implements ClientAccess {
   private final ClientThreadTaskQueue rotationTasks = new ClientThreadTaskQueue("rotation");
   private final ClientThreadTaskQueue runTickTasks = new ClientThreadTaskQueue("run-tick");

   public TaskScheduler() {
      EventBus eventBus = ClientAccess.eventBus;
      eventBus.subscribe(this);
   }

   public boolean scheduleRotationTask(Runnable task, int delay) {
      return this.rotationTasks.enqueue(null, task, delay);
   }

   public boolean scheduleRotationTask(Object owner, Runnable task, int delay) {
      Runnable guardedTask = guardOwnedTask(owner, task);
      return guardedTask != null && this.rotationTasks.enqueue(owner, guardedTask, delay);
   }

   public boolean scheduleRunTickTask(Runnable task) {
      return this.runTickTasks.enqueue(null, task, 1);
   }

   public boolean scheduleRunTickTask(Object owner, Runnable task) {
      Runnable guardedTask = guardOwnedTask(owner, task);
      return guardedTask != null && this.runTickTasks.enqueue(owner, guardedTask, 1);
   }

   private static Runnable guardOwnedTask(Object owner, Runnable task) {
      java.util.Objects.requireNonNull(task, "task");
      if (!(owner instanceof Module module)) {
         return task;
      }
      long expectedGeneration = module.getLifecycleGeneration();
      if (!ownsTask(module, expectedGeneration)) {
         return null;
      }
      return () -> {
         if (ownsTask(module, expectedGeneration)) {
            task.run();
         }
      };
   }

   static boolean ownsTask(Module module, long expectedGeneration) {
      return module != null
         && module.isToggled()
         && module.getLifecycleGeneration() == expectedGeneration;
   }

   public int cancelOwnedTasks(Object owner) {
      if (owner == null) {
         return 0;
      }
      return this.rotationTasks.cancelOwner(owner) + this.runTickTasks.cancelOwner(owner);
   }

   public Snapshot snapshot() {
      return new Snapshot(
         this.rotationTasks.queuedCount(),
         this.rotationTasks.outstandingCount(),
         this.runTickTasks.queuedCount(),
         this.runTickTasks.outstandingCount()
      );
   }

   @EventHandler(priority = -100)
   private void onRotationEvent(RotationRequestEvent event) {
      this.rotationTasks.run();
   }

   @EventHandler(priority = -100)
   private void onMinecraftRunTickEvent(MinecraftRunTickEvent event) {
      this.runTickTasks.run();
   }

   public boolean scheduleScreenChange(Screen screen) {
      return this.scheduleRunTickTask(() -> ClientAccess.schizoMinecraft.setScreen(screen));
   }

   @EventHandler
   private void onMinecraftDisconnect(MinecraftDisconnectEvent event) {
      this.rotationTasks.clear();
      this.runTickTasks.clear();
   }

   /** Stops accepting work and discards tasks that have not started. Running tasks are not interrupted. */
   public void shutdown() {
      this.rotationTasks.shutdown();
      this.runTickTasks.shutdown();
      ClientAccess.eventBus.unsubscribe(this);
   }

   private static final class ClientThreadTaskQueue {
      private final String name;
      private final BoundedCountdownTaskQueue tasks = new BoundedCountdownTaskQueue(
         BoundedCountdownTaskQueue.DEFAULT_CAPACITY,
         BoundedCountdownTaskQueue.DEFAULT_MAX_TASKS_PER_PASS
      );
      private final AtomicBoolean capacityWarningLogged = new AtomicBoolean();
      private final AtomicBoolean shutdown = new AtomicBoolean();

      private ClientThreadTaskQueue(String name) {
         this.name = name;
      }

      private boolean enqueue(Object owner, Runnable task, int delay) {
         if (this.shutdown.get()) {
            return false;
         }

         BoundedCountdownTaskQueue.Reservation reservation = this.tasks.reserve(owner, task, delay);
         if (reservation == null) {
            if (!this.shutdown.get()) {
               this.warnCapacity();
            }
            return false;
         }

         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft == null) {
            this.tasks.cancel(reservation);
            return false;
         }
         if (minecraft.isSameThread()) {
            boolean accepted = this.tasks.enqueue(reservation);
            if (accepted) {
               this.capacityWarningLogged.set(false);
            }
            return accepted;
         }

         try {
            ((BlockableEventLoop<Runnable>)minecraft).executeIfPossible(() -> this.tasks.enqueue(reservation));
            this.capacityWarningLogged.set(false);
            return true;
         } catch (RuntimeException dispatchFailure) {
            this.tasks.cancel(reservation);
            if (!this.shutdown.get()) {
               ClientAccess.logger.warn("Could not dispatch {} task to the Minecraft client thread", this.name, dispatchFailure);
            }
            return false;
         }
      }

      private void run() {
         this.tasks.runPass(failure -> ClientAccess.logger.error("Scheduled {} task failed", this.name, failure));
      }

      private int cancelOwner(Object owner) {
         return this.tasks.cancelOwner(owner);
      }

      private int queuedCount() {
         return this.tasks.queuedCount();
      }

      private int outstandingCount() {
         return this.tasks.outstandingCount();
      }

      private void clear() {
         this.tasks.clear();
         this.capacityWarningLogged.set(false);
      }

      private void shutdown() {
         if (this.shutdown.compareAndSet(false, true)) {
            this.tasks.close();
         }
      }

      private void warnCapacity() {
         if (this.capacityWarningLogged.compareAndSet(false, true)) {
            ClientAccess.logger.warn(
               "The {} task queue reached its capacity ({}); rejecting additional tasks until space is available",
               this.name,
               BoundedCountdownTaskQueue.DEFAULT_CAPACITY
            );
         }
      }
   }

   public record Snapshot(
      int rotationQueued,
      int rotationOutstanding,
      int runTickQueued,
      int runTickOutstanding
   ) {
      public int totalQueued() {
         return this.rotationQueued + this.runTickQueued;
      }

      public int totalOutstanding() {
         return this.rotationOutstanding + this.runTickOutstanding;
      }
   }
}
