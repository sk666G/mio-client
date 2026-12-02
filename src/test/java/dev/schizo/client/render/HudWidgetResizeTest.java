package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HudWidgetResizeTest {
   @Test void handleUsesConstantBoundedScreenSpaceGeometry() {
      assertEquals(5F, HudWidgetResize.handleExtent(20F, 10F));
      assertEquals(5F, HudWidgetResize.handleExtent(200F, 100F));
      assertEquals(2F, HudWidgetResize.handleExtent(2F, 100F));
      assertEquals(0F, HudWidgetResize.handleExtent(Float.NaN, 100F));
      org.junit.jupiter.api.Assertions.assertTrue(HudWidgetResize.handleContains(25, 25, 10, 10, 20, 20));
      org.junit.jupiter.api.Assertions.assertFalse(HudWidgetResize.handleContains(24.9, 25, 10, 10, 20, 20));
      org.junit.jupiter.api.Assertions.assertFalse(HudWidgetResize.handleContains(30, 30, 10, 10, 0, 20));
   }

   @Test void relativeGestureDoesNotJumpWhenGrabbedInsideTheHandle() {
      var gesture = new HudWidgetResize.Gesture(96, 97, 100, 100, 1, 1F);
      assertEquals(1F, gesture.scaleAt(96, 97, 1F));
      assertEquals(1.01F, gesture.scaleAt(97, 98, 1F));
      assertEquals(1.2F, gesture.scaleAt(116, 117, 1.01F));
      assertEquals(1F, gesture.scaleAt(96, 97, 1.2F));
   }

   @Test void relativeGestureUsesStableOriginalGeometryAndGlobalScale() {
      var gesture = new HudWidgetResize.Gesture(200, 80, 100, 40, 2, 1F);
      assertEquals(1.25F, gesture.scaleAt(250, 100, 1F));
      assertEquals(1.25F, gesture.scaleAt(250, 100, 1.5F));
      assertEquals(0.5F, gesture.scaleAt(-100, -100, 1F));
      assertEquals(2F, gesture.scaleAt(1000, 1000, 1F));
      assertEquals(1.25F, gesture.scaleAt(Double.NaN, 100, 1.25F));
      var invalid = new HudWidgetResize.Gesture(200, 80, 0, 40, 2, 1F);
      assertEquals(1.25F, invalid.scaleAt(250, 100, 1.25F));
   }

   @Test
   void calculatesScaleFromTheMoreRestrictiveAxis() {
      assertEquals(1.2F, HudWidgetResize.calculateScale(150.0, 120.0, 0.0, 0.0, 100.0, 100.0, 1.0F));
   }

   @Test
   void roundsDownToTwoDecimalPlaces() {
      assertEquals(1.23F, HudWidgetResize.calculateScale(123.9, 150.0, 0.0, 0.0, 100.0, 100.0, 1.0F));
   }

   @Test
   void clampsTheResultToTheSupportedWidgetScaleRange() {
      assertEquals(0.5F, HudWidgetResize.calculateScale(10.0, 10.0, 0.0, 0.0, 100.0, 100.0, 1.0F));
      assertEquals(2.0F, HudWidgetResize.calculateScale(500.0, 500.0, 0.0, 0.0, 100.0, 100.0, 1.0F));
   }

   @Test
   void preservesCurrentScaleForZeroOrNegativeDimensions() {
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, 0.0, 100.0, 1.25F));
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, 100.0, -1.0, 1.25F));
   }

   @Test
   void preservesCurrentScaleForNonFiniteInputs() {
      assertEquals(1.25F, HudWidgetResize.calculateScale(Double.NaN, 100.0, 0.0, 0.0, 100.0, 100.0, 1.25F));
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, Double.POSITIVE_INFINITY, 100.0, 1.25F));
      assertEquals(1.0F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, 100.0, 100.0, Float.NaN));
   }

   @Test
   void handlesPointerMovementBeforeTheWidgetOrigin() {
      assertEquals(0.5F, HudWidgetResize.calculateScale(-50.0, -50.0, 0.0, 0.0, 100.0, 100.0, 1.0F));
   }

   @Test
   void respectsGlobalHudScaleWhenConvertingPointerToLocalScale() {
      assertEquals(1.0F, HudWidgetResize.calculateScale(150.0, 150.0, 0.0, 0.0, 100.0, 100.0, 1.0F, 1.5));
      assertEquals(1.0F, HudWidgetResize.calculateScale(50.0, 50.0, 0.0, 0.0, 100.0, 100.0, 1.0F, 0.5));
      assertEquals(1.25F, HudWidgetResize.calculateScale(260.0, 100.0, 10.0, 0.0, 100.0, 40.0, 1.0F, 2.0));
   }

   @Test
   void clampsAndRoundsTheLocalScaleRatherThanTheRenderedScale() {
      assertEquals(1.23F, HudWidgetResize.calculateScale(246.9, 300.0, 0.0, 0.0, 100.0, 100.0, 1.0F, 2.0));
      assertEquals(0.5F, HudWidgetResize.calculateScale(10.0, 10.0, 0.0, 0.0, 100.0, 100.0, 1.0F, 2.0));
      assertEquals(2.0F, HudWidgetResize.calculateScale(200.0, 200.0, 0.0, 0.0, 100.0, 100.0, 1.0F, 0.5));
   }

   @Test
   void rejectsInvalidGlobalScaleAndOverflowedEffectiveDimensions() {
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, 100.0, 100.0, 1.25F, 0.0));
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, 100.0, 100.0, 1.25F, Double.NaN));
      assertEquals(1.25F, HudWidgetResize.calculateScale(100.0, 100.0, 0.0, 0.0, Double.MAX_VALUE, 100.0, 1.25F, 2.0));
   }
}
