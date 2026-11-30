package dev.schizo.client.gui.screens;

import java.util.BitSet;
import java.util.function.IntPredicate;

/** Consume repeated presses of keys that already performed a discrete action. */
final class DiscreteKeyLatch {
   private final BitSet held = new BitSet();

   boolean blocks(int key) {
      return key >= 0 && this.held.get(key);
   }

   void hold(int key) {
      if (key >= 0) this.held.set(key);
   }

   boolean release(int key) {
      if (!this.blocks(key)) return false;
      this.held.clear(key);
      return true;
   }

   /** Recover missed releases across screen transitions or window focus loss. */
   void reconcile(IntPredicate physicallyDown) {
      for (int key = this.held.nextSetBit(0); key >= 0; key = this.held.nextSetBit(key + 1)) {
         if (!physicallyDown.test(key)) this.held.clear(key);
      }
   }
}
