package dev.schizo.client.render;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaderCompilationResourcesTest {
   @Test void shaderFailurePreservesPrimaryAndDeletesAllocatedHandle() {
      var failure = new IllegalStateException("diagnostic failed");
      var deleted = new ArrayList<Integer>();
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         ShaderCompilationResources.compileShader(() -> 7, id -> { throw failure; }, deleted::add)));
      assertEquals(List.of(7), deleted);
   }

   @Test void fragmentFailureRetiresVertexAndProgram() {
      var deleted = new ArrayList<Integer>();
      var failure = new IllegalStateException("fragment failed");
      assertSame(failure, assertThrows(IllegalStateException.class, () ->
         ShaderCompilationResources.linkProgram(() -> 10, () -> 11, () -> {
            return ShaderCompilationResources.compileShader(() -> 12, id -> { throw failure; }, deleted::add);
         }, (p,v,f) -> fail("Must not link"), deleted::add, deleted::add)));
      assertEquals(List.of(12, 11, 10), deleted);
   }

   @Test void successfulLinkTransfersOnlyProgramOwnership() {
      var deleted = new ArrayList<Integer>();
      assertEquals(10, ShaderCompilationResources.linkProgram(() -> 10, () -> 11, () -> 12,
         (p,v,f) -> { assertEquals(10,p); assertEquals(11,v); assertEquals(12,f); },
         deleted::add, id -> fail("Program must survive")));
      assertEquals(List.of(11,12), deleted);
   }

   @Test void linkFailureAttemptsEveryCleanupAndSuppressesSecondaryErrors() {
      var deleted = new ArrayList<Integer>();
      var primary = new IllegalStateException("link");
      var cleanup = new IllegalStateException("delete");
      assertSame(primary, assertThrows(IllegalStateException.class, () ->
         ShaderCompilationResources.linkProgram(() -> 10, () -> 11, () -> 12,
            (p,v,f) -> { throw primary; }, id -> { deleted.add(id); if (id == 11) throw cleanup; }, deleted::add)));
      assertEquals(List.of(11,12,10), deleted);
      assertArrayEquals(new Throwable[]{cleanup}, primary.getSuppressed());
   }

   @Test void retirementFailureDoesNotDeleteTheSameHandleTwice() {
      var deleted = new ArrayList<Integer>();
      assertThrows(IllegalStateException.class, () ->
         ShaderCompilationResources.linkProgram(() -> 10, () -> 11, () -> 12,
            (p,v,f) -> {}, id -> { deleted.add(id); if (id == 11) throw new IllegalStateException(); }, deleted::add));
      assertEquals(List.of(11,12,10), deleted);
   }

   @Test void zeroAllocationDoesNotEnterCompilationOrCleanup() {
      assertThrows(IllegalStateException.class, () -> ShaderCompilationResources.compileShader(
         () -> 0, id -> fail("No shader"), id -> fail("No shader")));
      assertThrows(IllegalStateException.class, () -> ShaderCompilationResources.linkProgram(
         () -> 0, () -> fail("No program"), () -> fail("No program"),
         (p,v,f) -> fail("No program"), id -> fail("No program"), id -> fail("No program")));
   }
}
