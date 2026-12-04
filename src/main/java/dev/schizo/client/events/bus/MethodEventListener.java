/*
 * ─────────────────────────────────────────────
 * Licensed under the MIT License.
 *
 * Zio is not affiliated with or endorsed by Mio.
 * Provided "as is", without warranty of any kind.
 * ─────────────────────────────────────────────
 */

package dev.schizo.client.events.bus;

import dev.schizo.client.events.EventHandler;
import dev.schizo.client.profiling.EventProfiler;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;

public final class MethodEventListener implements EventListener {
   // A factory is unbound: it captures no subscriber or profiler. Repeated enable/disable
   // cycles therefore reuse the generated lambda class without retaining old instances.
   private static final ClassValue<ConcurrentHashMap<Method, MethodHandle>> FACTORIES = new ClassValue<>() {
      @Override
      protected ConcurrentHashMap<Method, MethodHandle> computeValue(Class<?> type) {
         return new ConcurrentHashMap<>();
      }
   };

   static MethodHandle factoryFor(Class<?> declaringClass, Method handlerMethod) {
      return FACTORIES.get(declaringClass).computeIfAbsent(handlerMethod, method -> {
         try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(declaringClass, MethodHandles.lookup());
            MethodType handlerType = MethodType.methodType(void.class, method.getParameterTypes()[0]);
            boolean isStatic = Modifier.isStatic(method.getModifiers());
            MethodHandle implementation = isStatic
               ? lookup.findStatic(declaringClass, method.getName(), handlerType)
               : lookup.findVirtual(declaringClass, method.getName(), handlerType);
            MethodType factoryType = isStatic
               ? MethodType.methodType(Consumer.class)
               : MethodType.methodType(Consumer.class, declaringClass);
            return LambdaMetafactory.metafactory(lookup, "accept", factoryType,
               MethodType.methodType(void.class, Object.class), implementation, handlerType).getTarget();
         } catch (RuntimeException | Error failure) {
            throw failure;
         } catch (Throwable failure) {
            throw new IllegalStateException("Cannot create event handler factory " + method, failure);
         }
      });
   }

   private final Class<?> eventType;
   private final boolean staticListener;
   private final int priority;
   private final Consumer<Object> consumer;
   private final EventProfiler.CallbackHandle profileHandle;
   private final String diagnosticName;

   @SuppressWarnings("unchecked")
   public MethodEventListener(Class<?> declaringClass, Object subscriber, Method handlerMethod) {
      this(declaringClass, subscriber, handlerMethod, EventProfiler.GLOBAL,
         subscriber == null ? declaringClass.getSimpleName() : subscriber.getClass().getSimpleName(), null);
   }

   public MethodEventListener(Class<?> declaringClass, Object subscriber, Method handlerMethod,
      EventProfiler profiler, String ownerName, String moduleName) {
      this.eventType = handlerMethod.getParameterTypes()[0];
      this.staticListener = Modifier.isStatic(handlerMethod.getModifiers());
      this.priority = handlerMethod.getAnnotation(EventHandler.class).priority();
      this.diagnosticName = ownerName + "#" + handlerMethod.getName();
      try {
         MethodHandle factory = factoryFor(declaringClass, handlerMethod);
         this.consumer = this.staticListener
            ? (Consumer<Object>)factory.invoke()
            : (Consumer<Object>)factory.invoke(subscriber);
      } catch (Throwable failure) {
         throw new IllegalStateException("Cannot register event handler " + handlerMethod, failure);
      }
      this.profileHandle = profiler.registerCallback(ownerName, moduleName, handlerMethod.getName(), this.eventType.getSimpleName());
   }

   @Override
   public String diagnosticName() {
      return this.diagnosticName;
   }

   @Override
   public Class<?> getEventType() {
      return this.eventType;
   }

   @Override
   public boolean isStatic() {
      return this.staticListener;
   }

   @Override
   public int getPriority() {
      return this.priority;
   }

   @Override
   public EventProfiler.CallbackHandle profileHandle() {
      return this.profileHandle;
   }

   @Override
   public void call(Object event) {
      try {
         this.consumer.accept(event);
      } catch (RuntimeException | Error failure) {
         throw failure;
      } catch (Throwable checkedFailure) {
         // LambdaMetafactory can adapt handlers declaring checked exceptions to Consumer.
         // Normalize them so event diagnostics and cleanup dispatch cannot be bypassed.
         throw new IllegalStateException("Checked exception from event handler " + this.diagnosticName, checkedFailure);
      }
   }
}
