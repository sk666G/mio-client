/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.events.bus;

import dev.schizo.client.events.Cancellable;
import dev.schizo.client.events.EventHandler;
import dev.schizo.client.modules.Module;
import dev.schizo.client.profiling.EventProfiler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class EventBus implements EventDispatcher {
   private final EventProfiler profiler;
   private final EventFailureTracker failureTracker;
   // Instance and explicit class subscriptions may share the same static handler.
   // Serialize ownership mutations together; dispatch still uses lock-free snapshots.
   private final Object ownershipLock = new Object();
   private final Map<Object, List<HandlerBinding>> instanceListenerCache = new IdentityHashMap<>();
   private final Map<Class<?>, List<HandlerBinding>> staticListenerCache = new HashMap<>();
   private final Map<Method, StaticRegistration> staticRegistrations = new HashMap<>();

   private record HandlerBinding(Method method, EventListener listener) {}

   private static final class StaticRegistration {
      private final EventListener listener;
      private int owners = 1;

      private StaticRegistration(EventListener listener) {
         this.listener = listener;
      }
   }

   // Cache only class metadata, never subscriber instances or profiler handles.
   private static final ClassValue<List<Method>> HANDLER_METHODS = new ClassValue<>() {
      @Override
      protected List<Method> computeValue(Class<?> listenerClass) {
         List<Method> methods = new ArrayList<>();
         for (Class<?> type = listenerClass; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
               if (method.isAnnotationPresent(EventHandler.class)
                  && method.getReturnType() == void.class
                  && method.getParameterCount() == 1
                  && !method.getParameterTypes()[0].isPrimitive()) {
                  // Virtual invocation of an annotated ancestor reaches the overriding method.
                  // If that override is already annotated, keep its priority and invoke it once.
                  if (methods.stream().noneMatch(derived -> overrides(derived, method))) {
                     methods.add(method);
                  }
               }
            }
         }
         return List.copyOf(methods);
      }
   };
   private final Map<Class<?>, EventListener[]> listenersByEventClass = new ConcurrentHashMap<>();

   private static boolean overrides(Method derived, Method ancestor) {
      int baseFlags = ancestor.getModifiers();
      int derivedFlags = derived.getModifiers();
      Class<?> baseClass = ancestor.getDeclaringClass();
      Class<?> derivedClass = derived.getDeclaringClass();
      if (baseClass == derivedClass || !baseClass.isAssignableFrom(derivedClass)
         || Modifier.isPrivate(baseFlags) || Modifier.isStatic(baseFlags)
         || Modifier.isPrivate(derivedFlags) || Modifier.isStatic(derivedFlags)
         || !ancestor.getName().equals(derived.getName())
         || ancestor.getParameterTypes()[0] != derived.getParameterTypes()[0]) {
         return false;
      }
      return Modifier.isPublic(baseFlags) || Modifier.isProtected(baseFlags)
         || (baseClass.getPackageName().equals(derivedClass.getPackageName())
            && baseClass.getClassLoader() == derivedClass.getClassLoader());
   }

   public EventBus() {
      this(EventProfiler.GLOBAL, EventFailureTracker.GLOBAL);
   }

   public EventBus(EventProfiler profiler) {
      this(profiler, EventFailureTracker.GLOBAL);
   }

   EventBus(EventProfiler profiler, EventFailureTracker failureTracker) {
      this.profiler = java.util.Objects.requireNonNull(profiler);
      this.failureTracker = java.util.Objects.requireNonNull(failureTracker);
   }

   @Override
   public void subscribe(Object subscriber) {
      java.util.Objects.requireNonNull(subscriber, "subscriber");
      synchronized (this.ownershipLock) {
         if (this.instanceListenerCache.containsKey(subscriber)) return;
         List<HandlerBinding> listeners = this.collectListeners(subscriber.getClass(), subscriber);
         this.subscribeBindings(listeners);
         this.instanceListenerCache.put(subscriber, listeners);
      }
   }

   @Override
   public void unsubscribe(Object subscriber) {
      synchronized (this.ownershipLock) {
         List<HandlerBinding> listeners = this.instanceListenerCache.remove(subscriber);
         if (listeners != null) this.unsubscribeBindings(listeners);
      }
   }

   int cachedSubscriberCount() {
      synchronized (this.ownershipLock) {
         return this.instanceListenerCache.size();
      }
   }

   @Override
   public void subscribeStatic(Class<?> listenerClass) {
      java.util.Objects.requireNonNull(listenerClass, "listenerClass");
      synchronized (this.ownershipLock) {
         if (this.staticListenerCache.containsKey(listenerClass)) return;
         List<HandlerBinding> listeners = this.collectListeners(listenerClass, null);
         this.subscribeBindings(listeners);
         this.staticListenerCache.put(listenerClass, listeners);
      }
   }

   @Override
   public void unsubscribeStatic(Class<?> listenerClass) {
      synchronized (this.ownershipLock) {
         List<HandlerBinding> listeners = this.staticListenerCache.remove(listenerClass);
         if (listeners != null) this.unsubscribeBindings(listeners);
      }
   }

   // Called only under ownershipLock. Construct all callbacks before changing dispatch state.
   private List<HandlerBinding> collectListeners(Class<?> listenerClass, Object subscriber) {
      List<HandlerBinding> listeners = new ArrayList<>();
      String moduleName = subscriber instanceof Module module ? module.getName() : null;
      String ownerName = moduleName == null
         ? listenerClass.getName()
         : moduleName + " (" + listenerClass.getName() + ")";
      for (Method method : HANDLER_METHODS.get(listenerClass)) {
         if (Modifier.isStatic(method.getModifiers())) {
            StaticRegistration shared = this.staticRegistrations.get(method);
            EventListener listener = shared == null
               ? new MethodEventListener(method.getDeclaringClass(), null, method, this.profiler,
                  method.getDeclaringClass().getName(), null)
               : shared.listener;
            listeners.add(new HandlerBinding(method, listener));
         } else if (subscriber != null) {
            listeners.add(new HandlerBinding(method,
               new MethodEventListener(method.getDeclaringClass(), subscriber, method,
                  this.profiler, ownerName, moduleName)));
         }
      }
      return List.copyOf(listeners);
   }

   private void subscribeBindings(List<HandlerBinding> bindings) {
      int installed = 0;
      try {
         for (HandlerBinding binding : bindings) {
            EventListener listener = binding.listener();
            if (listener.isStatic()) {
               StaticRegistration shared = this.staticRegistrations.get(binding.method());
               if (shared == null) {
                  this.subscribeListener(listener);
                  this.staticRegistrations.put(binding.method(), new StaticRegistration(listener));
               } else {
                  shared.owners++;
               }
            } else {
               this.subscribeListener(listener);
            }
            installed++;
         }
      } catch (RuntimeException | Error failure) {
         for (int i = installed - 1; i >= 0; i--) {
            try {
               this.unsubscribeBinding(bindings.get(i));
            } catch (RuntimeException | Error rollbackFailure) {
               if (rollbackFailure != failure) failure.addSuppressed(rollbackFailure);
            }
         }
         throw failure;
      }
   }

   private void unsubscribeBindings(List<HandlerBinding> bindings) {
      // Continue independent cleanup when a custom direct listener's equality
      // implementation throws. Preserve the first failure for the caller.
      Throwable firstFailure = null;
      for (HandlerBinding binding : bindings) {
         try {
            this.unsubscribeBinding(binding);
         } catch (RuntimeException | Error failure) {
            if (firstFailure == null) firstFailure = failure;
            else if (firstFailure != failure) firstFailure.addSuppressed(failure);
         }
      }
      if (firstFailure instanceof RuntimeException failure) throw failure;
      if (firstFailure instanceof Error failure) throw failure;
   }

   private void unsubscribeBinding(HandlerBinding binding) {
      if (!binding.listener().isStatic()) {
         this.unsubscribeListener(binding.listener());
         return;
      }
      StaticRegistration shared = this.staticRegistrations.get(binding.method());
      if (shared == null) return;
      if (shared.owners == 1) {
         this.unsubscribeListener(shared.listener);
         this.staticRegistrations.remove(binding.method());
      } else {
         shared.owners--;
      }
   }

   @Override
   public void subscribeListener(EventListener listener) {
      Class<?> eventType = listener.getEventType();
      this.listenersByEventClass.compute(eventType, (ignored, current) -> {
         EventListener[] previous = current == null ? new EventListener[0] : current;
         for (EventListener existing : previous) {
            if (this.matchesListener(existing, listener)) {
               return previous;
            }
         }

         int insertionIndex = 0;
         while (insertionIndex < previous.length
            && listener.getPriority() <= previous[insertionIndex].getPriority()) {
            insertionIndex++;
         }

         EventListener[] updated = new EventListener[previous.length + 1];
         System.arraycopy(previous, 0, updated, 0, insertionIndex);
         updated[insertionIndex] = new Subscription(listener);
         System.arraycopy(previous, insertionIndex, updated, insertionIndex + 1,
            previous.length - insertionIndex);
         return updated;
      });
   }

   @Override
   public void unsubscribeListener(EventListener listener) {
      this.listenersByEventClass.computeIfPresent(listener.getEventType(), (ignored, current) -> {
         int kept = 0;
         for (EventListener existing : current) {
            if (!this.matchesListener(existing, listener)) {
               kept++;
            }
         }
         if (kept == current.length) {
            return current;
         }
         if (kept == 0) {
            for (EventListener existing : current) {
               if (this.matchesListener(existing, listener) && existing instanceof Subscription subscription) {
                  subscription.deactivate();
               }
            }
            return null;
         }

         EventListener[] updated = new EventListener[kept];
         int target = 0;
         for (EventListener existing : current) {
            if (this.matchesListener(existing, listener)) {
               if (existing instanceof Subscription subscription) {
                  subscription.deactivate();
               }
            } else {
               updated[target++] = existing;
            }
         }
         return updated;
      });
   }

   /**
    * Returns whether an event has subscribers without allocating an event object.
    */
   public boolean hasListeners(Class<?> eventType) {
      EventListener[] listeners = this.listenersByEventClass.get(eventType);
      return listeners != null && listeners.length != 0;
   }

   @Override
   public Object post(Object event) {
      EventListener[] listeners = this.listenersByEventClass.get(event.getClass());
      if (listeners != null) {
         for (int index = 0; index < listeners.length; index++) {
            this.invokeListener(listeners[index], event);
         }
      }
      return event;
   }

   /**
    * Dispatches cleanup events to every listener even when an earlier listener throws a RuntimeException.
    * Errors remain fail-fast. The first runtime failure is rethrown after dispatch with later failures suppressed.
    */
   public Object postCleanup(Object event) {
      EventListener[] listeners = this.listenersByEventClass.get(event.getClass());
      RuntimeException firstFailure = null;
      if (listeners != null) {
         for (EventListener listener : listeners) {
            try {
               this.invokeListener(listener, event);
            } catch (RuntimeException failure) {
               if (firstFailure == null) {
                  firstFailure = failure;
               } else if (firstFailure != failure) {
                  firstFailure.addSuppressed(failure);
               }
            }
         }
      }
      if (firstFailure != null) {
         throw firstFailure;
      }
      return event;
   }

   @Override
   public Cancellable postCancellable(Cancellable event) {
      EventListener[] listeners = this.listenersByEventClass.get(event.getClass());
      if (listeners != null) {
         event.setCancelled(false);
         for (int index = 0; index < listeners.length; index++) {
            EventListener listener = listeners[index];
            this.invokeListener(listener, event);
            if (event.isCancelled()) {
               break;
            }
         }
      }
      return event;
   }
   private boolean matchesListener(EventListener registered, EventListener requested) {
      if (registered == requested) {
         return true;
      }
      return registered instanceof Subscription subscription
         ? subscription.matches(requested)
         : registered.equals(requested);
   }

   private void invokeListener(EventListener listener, Object event) {
      if (listener instanceof Subscription subscription && !subscription.isActive()) {
         return;
      }
      try {
         if (this.profiler.isEnabled()) {
            this.callProfiled(listener, event);
         } else {
            listener.call(event);
         }
      } catch (RuntimeException | Error failure) {
         try {
            this.failureTracker.record(listener, event, failure);
         } catch (RuntimeException | Error diagnosticFailure) {
            if (diagnosticFailure != failure) {
               failure.addSuppressed(diagnosticFailure);
            }
         }
         throw failure;
      }
   }

   /**
    * Each registration gets its own immutable dispatch identity. Unsubscribing
    * deactivates that identity before publishing the replacement listener array,
    * so an in-flight dispatch cannot invoke it after a later resubscription.
    */
   private static final class Subscription implements EventListener {
      private final EventListener delegate;
      private final AtomicBoolean active = new AtomicBoolean(true);

      private Subscription(EventListener delegate) {
         this.delegate = delegate;
      }

      private boolean matches(EventListener requested) {
         return this.delegate == requested || this.delegate.equals(requested);
      }

      private boolean isActive() {
         return this.active.get();
      }

      private void deactivate() {
         this.active.set(false);
      }

      @Override
      public String diagnosticName() {
         return this.delegate.diagnosticName();
      }

      @Override
      public EventProfiler.CallbackHandle profileHandle() {
         return this.delegate.profileHandle();
      }

      @Override
      public boolean isStatic() {
         return this.delegate.isStatic();
      }

      @Override
      public Class<?> getEventType() {
         return this.delegate.getEventType();
      }

      @Override
      public int getPriority() {
         return this.delegate.getPriority();
      }

      @Override
      public void call(Object event) {
         if (this.active.get()) {
            this.delegate.call(event);
         }
      }
   }

   private void callProfiled(EventListener listener, Object event) {
      EventProfiler.CallbackHandle handle = listener.profileHandle();
      if (handle == null) {
         listener.call(event);
         return;
      }
      EventProfiler.Epoch epoch = this.profiler.captureEpoch();
      long startedAt = this.profiler.nanoTime();
      Throwable callbackFailure = null;
      try {
         listener.call(event);
      } catch (RuntimeException | Error failure) {
         callbackFailure = failure;
         throw failure;
      } finally {
         try {
            this.profiler.recordCallback(handle, this.profiler.nanoTime() - startedAt, epoch);
         } catch (RuntimeException | Error profilingFailure) {
            if (callbackFailure == null) throw profilingFailure;
            if (callbackFailure != profilingFailure) callbackFailure.addSuppressed(profilingFailure);
         }
      }
   }
}

