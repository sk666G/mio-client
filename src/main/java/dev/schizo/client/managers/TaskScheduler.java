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
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class TaskScheduler implements ClientAccess {
   private final ClientThreadTaskQueue rotationTasks;
   private final ClientThreadTaskQueue runTickTasks;

   public TaskScheduler() {
      this(() -> Minecraft.getInstance() != null);
   }

   // The availability check is separate from task admission; neither touches world state.
   TaskScheduler(BooleanSupplier clientAvailable) {
      Objects.requireNonNull(clientAvailable, "clientAvailable");
      this.rotationTasks = new ClientThreadTaskQueue("rotation", clientAvailable);
      this.runTickTasks = new ClientThreadTaskQueue("run-tick", clientAvailable);
      EventBus eventBus = ClientAccess.eventBus;
      eventBus.subscribe(this);
   }

   public boolean scheduleRotationTask(Runnable task, int delay) {
      return this.rotationTasks.enqueue(null, task, delay);
   }

   public boolean scheduleRotationTask(Object owner, Runnable task, int delay) {
      return this.rotationTasks.enqueue(owner, task, delay);
   }

   public boolean scheduleRunTickTask(Runnable task) {
      return this.runTickTasks.enqueue(null, task, 1);
   }

   public boolean scheduleRunTickTask(Object owner, Runnable task) {
      return this.runTickTasks.enqueue(owner, task, 1);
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
      private final BooleanSupplier clientAvailable;
      private final BoundedCountdownTaskQueue tasks = new BoundedCountdownTaskQueue(
         BoundedCountdownTaskQueue.DEFAULT_CAPACITY,
         BoundedCountdownTaskQueue.DEFAULT_MAX_TASKS_PER_PASS
      );
      private final AtomicBoolean capacityWarningLogged = new AtomicBoolean();
      private final AtomicBoolean shutdown = new AtomicBoolean();

      private ClientThreadTaskQueue(String name, BooleanSupplier clientAvailable) {
         this.name = name;
         this.clientAvailable = clientAvailable;
      }

      private boolean enqueue(Object owner, Runnable task, int delay) {
         if (this.shutdown.get() || !this.clientAvailable.getAsBoolean()) {
            return false;
         }

         // Admission is thread-safe. Only the client event handlers drain this queue.
         // Do not create a second, uncancellable Minecraft dispatch closure per task:
         // cancelling reservations could otherwise release capacity while those closures
         // (and their captured actions) remained in Minecraft's pending task queue.
         boolean accepted = this.tasks.offer(owner, task, delay);
         if (accepted) {
            this.capacityWarningLogged.set(false);
         } else if (!this.shutdown.get()) {
            this.warnCapacity();
         }
         return accepted;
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
