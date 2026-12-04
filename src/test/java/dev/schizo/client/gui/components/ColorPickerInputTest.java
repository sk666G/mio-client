package dev.schizo.client.gui.components;

import java.awt.Color;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorPickerInputTest {
   @Test void configuredRainbowModeIsIndependentOfSyncAndPersists() {
      var setting = new dev.schizo.client.settings.ColorSetting("Test", Color.RED);
      setting.setSynced(true);
      assertFalse(setting.isStoredRainbow());
      setting.setRainbow(true);
      assertTrue(setting.isStoredRainbow());
      var restored = new dev.schizo.client.settings.ColorSetting("Test", Color.BLACK);
      restored.fromJson(setting.toJson());
      assertTrue(restored.isStoredRainbow());
      assertTrue(restored.isSynced());
      restored.setRainbow(false);
      assertFalse(restored.isStoredRainbow());
      assertTrue(restored.isSynced());
      assertEquals(Color.RED, restored.getStoredColor());
   }

   @Test void hexFormattingPreservesLeadingZerosAndUnsignedAlpha() {
      for (int alpha : new int[]{0, 1, 127, 128, 254, 255}) {
         for (int rgb : new int[]{0, 1, 0x0012AB, 0xFF0000, 0xFFFFFF}) {
            Color value = new Color((alpha << 24) | rgb, true);
            assertEquals(String.format(java.util.Locale.ROOT, "#%08X", value.getRGB()), ColorPickerInput.format(value, false));
            assertEquals(String.format(java.util.Locale.ROOT, "#%06X", rgb), ColorPickerInput.format(value, true));
            assertEquals(value, ColorPickerInput.parse(ColorPickerInput.format(value, false), 0, false));
         }
      }
   }

   @Test void hexRoundTripsExactlyUsingArgbConvention() {
      Color value = new Color(0x12, 0x34, 0x56, 0x78);
      assertEquals("#78123456", ColorPickerInput.format(value, false));
      assertEquals(value, ColorPickerInput.parse("#78123456", 255, false));
      assertEquals("#123456", ColorPickerInput.format(value, true));
      assertEquals(new Color(0x12, 0x34, 0x56), ColorPickerInput.parse("#78123456", 0, true));
   }

   @Test void rgbShorthandAndSixDigitsPreserveExistingAlpha() {
      assertEquals(new Color(255, 0, 0, 60), ColorPickerInput.parse("#F00", 60, false));
      assertEquals(new Color(255, 0, 0, 60), ColorPickerInput.parse("ff0000", 60, false));
      assertEquals(new Color(255, 0, 0, 255), ColorPickerInput.parse("#F00", 60, true));
      assertEquals(new Color(255, 0, 0, 0), ColorPickerInput.parse("#00FF0000", 60, false));
   }

   @Test void hexCommitRejectsStaleAndInvalidInputBeforeWriting() {
      var writes = new java.util.ArrayList<Color>();
      Color initial = new Color(120, 0, 0, 90);
      assertEquals(ColorPickerInput.CommitResult.STALE,
         ColorPickerInput.commitDraft("#FF0000", initial, Color.BLUE, false, writes::add));
      assertEquals(ColorPickerInput.CommitResult.INVALID,
         ColorPickerInput.commitDraft("#XX0000", initial, initial, false, writes::add));
      assertEquals(ColorPickerInput.CommitResult.APPLIED,
         ColorPickerInput.commitDraft(ColorPickerInput.format(initial, false), initial, initial, false, writes::add));
      assertTrue(writes.isEmpty());
      assertEquals(ColorPickerInput.CommitResult.APPLIED,
         ColorPickerInput.commitDraft("#F00", initial, initial, false, writes::add));
      assertEquals(java.util.List.of(new Color(255, 0, 0, 90)), writes);
   }

   @Test void validationRejectionLeavesHexDraftRetryable() {
      Color initial = new Color(120, 0, 0, 90);
      var draft = new LegacyTextDraft("#FF0000");
      draft.selectAll();
      assertEquals(ColorPickerInput.CommitResult.REJECTED,
         ColorPickerInput.commitDraft(draft.text(), initial, initial, false, color -> {
            throw new IllegalArgumentException("rejected");
         }));
      assertEquals("#FF0000", draft.selectedText());
      assertThrows(IllegalStateException.class, () ->
         ColorPickerInput.commitDraft(draft.text(), initial, initial, false, color -> {
            throw new IllegalStateException("unexpected");
         }));
      var writes = new java.util.ArrayList<Color>();
      assertEquals(ColorPickerInput.CommitResult.APPLIED,
         ColorPickerInput.commitDraft(draft.text(), initial, initial, false, writes::add));
      assertEquals(java.util.List.of(new Color(255, 0, 0, 90)), writes);
   }

   @Test void hexDraftSupportsSelectionReplacementAndPartialInput() {
      var draft = new LegacyTextDraft("#FF0000");
      draft.selectAll();
      assertTrue(ColorPickerInput.insertDraft(draft, "#12ABEF"));
      assertEquals("#12ABEF", draft.text());
      draft.home();
      draft.right();
      draft.right(true);
      draft.right(true);
      assertEquals("12", draft.selectedText());
      assertTrue(ColorPickerInput.insertDraft(draft, "34"));
      assertEquals("#34ABEF", draft.text());
      assertTrue(ColorPickerInput.insertDraft(draft, "a"));
      assertEquals("#34aABEF", draft.text());
   }

   @Test void invalidOrOversizedHexPastePreservesSelection() {
      var draft = new LegacyTextDraft("#123456");
      draft.selectAll();
      assertFalse(ColorPickerInput.insertDraft(draft, "#123456789"));
      assertFalse(ColorPickerInput.insertDraft(draft, "#12GG56"));
      assertFalse(ColorPickerInput.insertDraft(draft, "#12 56"));
      assertEquals("#123456", draft.selectedText());
      assertEquals("#123456", draft.text());
   }

   @Test void invalidTextCannotBecomeAColor() {
      for (String invalid : new String[]{"", "#", "#12", "#12XYZ4", "0xFF0000", "#-12345", "#123456789"}) {
         assertNull(ColorPickerInput.parse(invalid, 255, false));
      }
      assertNull(ColorPickerInput.parse(null, 255, false));
   }

   @Test void previewRemainsCenteredAcrossFontHeightsAndStylePadding() {
      assertEquals(2, ColorPickerInput.previewOffset(12));
      assertEquals(4, ColorPickerInput.previewOffset(16));
      assertEquals(0, ColorPickerInput.previewOffset(5));
      assertEquals(0, ColorPickerInput.previewOffset(Integer.MIN_VALUE));
      for (int height = ColorPickerInput.PREVIEW_SIZE; height <= 128; height++) {
         int top = ColorPickerInput.previewOffset(height);
         int bottom = height - top - ColorPickerInput.PREVIEW_SIZE;
         assertTrue(top >= 0);
         assertTrue(bottom >= top && bottom - top <= 1);
      }
   }

   @Test void normalizedMarkerFollowsCurrentTrackGeometry() {
      assertEquals(50F, ColorPickerInput.markerOffset(0.5F, 101));
      assertEquals(100F, ColorPickerInput.markerOffset(0.5F, 201));
      assertEquals(0F, ColorPickerInput.markerOffset(-1F, 101));
      assertEquals(100F, ColorPickerInput.markerOffset(2F, 101));
      assertEquals(0F, ColorPickerInput.markerOffset(Float.NaN, 101));
      assertEquals(0F, ColorPickerInput.markerOffset(0.5F, 1));
      assertEquals(0F, ColorPickerInput.markerOffset(1F, 0));
      for (int size : new int[]{2, 15, 101, 240}) {
         for (int pixel = 0; pixel < size; pixel++) {
            float fraction = ColorPickerInput.fraction(10 + pixel, 10, size);
            assertEquals(pixel, ColorPickerInput.markerOffset(fraction, size), 0.0001F);
         }
      }
   }

   @Test void actionButtonsCoverTheWholeVisibleRowWithoutOverlap() {
      for (int width : new int[]{1, 80, 81, 92}) {
         double middle = 10 + width / 2.0;
         assertTrue(ColorPickerInput.actionHit(10, 20, 10, 20, width, 12, false));
         assertFalse(ColorPickerInput.actionHit(middle, 20, 10, 20, width, 12, false));
         assertTrue(ColorPickerInput.actionHit(middle, 20, 10, 20, width, 12, true));
         assertFalse(ColorPickerInput.actionHit(10 + width, 20, 10, 20, width, 12, true));
         assertFalse(ColorPickerInput.actionHit(middle, 32, 10, 20, width, 12, true));
      }
      assertFalse(ColorPickerInput.actionHit(Double.NaN, 20, 10, 20, 80, 12, false));
      assertFalse(ColorPickerInput.actionHit(10, 20, 10, 20, 0, 12, false));
   }

   @Test void onlyIdlePickersCanSkipClippedRendering() {
      assertTrue(ColorPickerInput.canCull(false, false));
      assertFalse(ColorPickerInput.canCull(true, false));
      assertFalse(ColorPickerInput.canCull(false, true));
      assertFalse(ColorPickerInput.canCull(true, true));
   }

   @Test void unchangedPointerSkipsColorConversionButHueSurvivesGrayAndBlack() {
      float[] hsb = {0F, 0F, 0F};
      assertFalse(ColorPickerInput.updateHue(hsb, 0F));
      assertTrue(ColorPickerInput.updateHue(hsb, 0.5F));
      assertFalse(ColorPickerInput.updateHue(hsb, 0.5F));
      assertEquals(Color.BLACK, Color.getHSBColor(hsb[0], hsb[1], hsb[2]));
      assertTrue(ColorPickerInput.updateSaturationBrightness(hsb, 1F, 1F));
      assertEquals(Color.CYAN, Color.getHSBColor(hsb[0], hsb[1], hsb[2]));
      assertFalse(ColorPickerInput.updateSaturationBrightness(hsb, 1F, 1F));
   }

   @Test void dragMappingIsClampedAndRejectsInvalidCoordinates() {
      assertEquals(0F, ColorPickerInput.fraction(4, 5, 101));
      assertEquals(0.5F, ColorPickerInput.fraction(55, 5, 101));
      assertEquals(1F, ColorPickerInput.fraction(105, 5, 101));
      assertEquals(1F, ColorPickerInput.fraction(999, 5, 101));
      assertTrue(Float.isNaN(ColorPickerInput.fraction(Double.NaN, 5, 101)));
      assertTrue(Float.isNaN(ColorPickerInput.fraction(10, 5, 0)));
   }
}
