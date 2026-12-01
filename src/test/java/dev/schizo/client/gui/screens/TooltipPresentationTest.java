package dev.schizo.client.gui.screens;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TooltipPresentationTest {
   @Test void revealIsTimeBasedAndHeadingChangesRestartIt() {
      var presentation = new TooltipPresentation();
      long start = 1_000_000_000L;
      assertEquals(0F, presentation.opacity("Module\nReady", start, false, false));
      assertEquals(0F, presentation.opacity("Module\nReady", start + 179_000_000L, false, false));
      assertEquals(TooltipPresentation.MIN_VISIBLE_OPACITY, presentation.opacity("Module\nReady", start + 180_000_000L, false, false), 0.0001F);
      assertEquals(0.97F, presentation.opacity("Module\nUpdated", start + 235_000_000L, false, false), 0.0001F);
      assertEquals(1F, presentation.opacity("Module\nUpdated again", start + 290_000_000L, false, false));
      assertEquals(0F, presentation.opacity("Other", start + 300_000_000L, false, false));
   }

   @Test void captureAndLeavingImmediatelyCancelPendingAndVisibleTooltips() {
      var presentation = new TooltipPresentation();
      presentation.opacity("Module", 0L, false, true);
      assertEquals(1F, presentation.opacity("Module", 180_000_000L, false, true));
      assertEquals(0F, presentation.opacity("Module", 200_000_000L, true, true));
      assertEquals(0F, presentation.opacity("Module", 300_000_000L, false, true));
      assertEquals(0F, presentation.opacity("", 490_000_000L, false, true));
      assertEquals(0F, presentation.opacity("Module", 500_000_000L, false, true));
   }

   @Test void animationSpeedScalesFadeWithoutChangingHoverDelay() {
      var presentation = new TooltipPresentation();
      long start = 1_000_000_000L;
      assertEquals(0F, presentation.opacity("Help", start, false, false, 2F));
      assertEquals(0F, presentation.opacity("Help", start + 179_000_000L, false, false, 2F));
      assertEquals(1F, presentation.opacity("Help", start + 235_000_000L, false, false, 2F));
      presentation.reset();
      presentation.opacity("Help", start, false, false, 0.5F);
      assertEquals(0.97F, presentation.opacity("Help", start + 290_000_000L, false, false, 0.5F), 0.0001F);
      assertEquals(1F, presentation.opacity("Help", start + 400_000_000L, false, false, 0.5F));
      presentation.reset();
      presentation.opacity("Help", start, false, false, Float.NaN);
      assertEquals(1F, presentation.opacity("Help", start + 290_000_000L, false, false, Float.NaN));
   }

   @Test void changingSpeedOrMotionPolicyCannotDimAnAlreadyRevealedTooltip() {
      var presentation = new TooltipPresentation();
      long start = 1_000_000_000L;
      presentation.opacity("Help", start, false, false, 2F);
      float revealed = presentation.opacity("Help", start + 210_000_000L, false, false, 2F);
      assertTrue(revealed > TooltipPresentation.MIN_VISIBLE_OPACITY);
      assertEquals(revealed, presentation.opacity("Help", start + 211_000_000L, false, false, 0.25F));
      assertEquals(1F, presentation.opacity("Help", start + 212_000_000L, false, true, 0.25F));
      assertEquals(1F, presentation.opacity("Help", start + 213_000_000L, false, false, 0.25F));
      assertEquals(0F, presentation.opacity("Other", start + 214_000_000L, false, false));
      assertEquals(TooltipPresentation.MIN_VISIBLE_OPACITY,
         presentation.opacity("Other", start + 394_000_000L, false, false));
   }

   @Test void reducedMotionSkipsFadeButPreservesHoverDelay() {
      var presentation = new TooltipPresentation();
      assertEquals(0F, presentation.opacity("Help", 10L, false, true));
      assertEquals(0F, presentation.opacity("Help", 179_000_010L, false, true));
      assertEquals(1F, presentation.opacity("Help", 180_000_010L, false, true));
      presentation.reset();
      assertEquals(0F, presentation.opacity("Help", 200_000_010L, false, true));
   }
}
