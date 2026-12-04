package dev.schizo.client.gui.components;

import java.awt.Color;
import java.util.HexFormat;
import java.util.Objects;
import java.util.function.Consumer;

/** Exact stored-color editing; eight-digit strings use the existing ARGB convention. */
final class ColorPickerInput {
   private ColorPickerInput() {}
   private static final HexFormat HEX = HexFormat.of().withUpperCase();

   static float fraction(double pointer, int start, int size) {
      if (!Double.isFinite(pointer) || size <= 0) return Float.NaN;
      return (float)Math.max(0, Math.min(1, (pointer - start) / Math.max(1, size - 1)));
   }

   static final int PREVIEW_SIZE = 8;

   /** Center the preview in the actual row, snapping to a whole logical pixel. */
   static int previewOffset(int rowHeight) {
      return (Math.max(PREVIEW_SIZE, rowHeight) - PREVIEW_SIZE) / 2;
   }

   /** Hidden idle pickers can skip geometry, but never interrupt an input owner. */
   static boolean canCull(boolean editing, boolean dragging) {
      return !editing && !dragging;
   }

   /** Retain the unquantized picker state, but avoid recomputing RGB for unchanged input. */
   static boolean updateHue(float[] hsb, float hue) {
      if (hsb[0] == hue) return false;
      hsb[0] = hue;
      return true;
   }

   static boolean updateSaturationBrightness(float[] hsb, float saturation, float brightness) {
      if (hsb[1] == saturation && hsb[2] == brightness) return false;
      hsb[1] = saturation;
      hsb[2] = brightness;
      return true;
   }

   /** The two action buttons occupy adjacent, non-overlapping halves of the visible row. */
   static boolean actionHit(double x, double y, int left, int top, int width, int height, boolean rightHalf) {
      if (width <= 0 || height <= 0) return false;
      double middle = left + width / 2.0;
      double start = rightHalf ? middle : left;
      double end = rightHalf ? left + (double)width : middle;
      return x >= start && x < end && y >= top && y < top + (double)height;
   }

   /** Inverse of fraction() for a normalized visual marker, including tiny tracks. */
   static float markerOffset(float fraction, int size) {
      if (!Float.isFinite(fraction) || size <= 1) return 0F;
      return Math.max(0F, Math.min(1F, fraction)) * (size - 1);
   }

   private static final java.util.regex.Pattern HEX_DRAFT =
      java.util.regex.Pattern.compile("#?[0-9A-Fa-f]{0,8}");

   /** Insert a valid partial hex value atomically, preserving the current selection on rejection. */
   static boolean insertDraft(LegacyTextDraft draft, String input) {
      if (draft == null || input == null || input.isEmpty()) return false;
      String normalized = input.strip();
      if (normalized.isEmpty() || normalized.length() > 9) return false;
      int remaining = draft.text().length() - (draft.selectionEnd() - draft.selectionStart());
      if (remaining + normalized.length() > 9) return false;
      String candidate = draft.text().substring(0, draft.selectionStart()) + normalized
         + draft.text().substring(draft.selectionEnd());
      if (!HEX_DRAFT.matcher(candidate).matches()) return false;
      draft.insert(normalized);
      return true;
   }

   enum CommitResult { APPLIED, STALE, INVALID, REJECTED }

   /** Do not commit stale or invalid text; a validation rejection leaves the draft retryable. */
   static CommitResult commitDraft(String text, Color original, Color live, boolean opaque, Consumer<Color> write) {
      if (!Objects.equals(original, live)) return CommitResult.STALE;
      if (original == null) return CommitResult.INVALID;
      Color proposed = parse(text, original.getAlpha(), opaque);
      if (proposed == null) return CommitResult.INVALID;
      if (proposed.equals(live)) return CommitResult.APPLIED;
      try {
         write.accept(proposed);
         return CommitResult.APPLIED;
      } catch (IllegalArgumentException rejected) {
         return CommitResult.REJECTED;
      }
   }

   static Color parse(String text, int currentAlpha, boolean opaque) {
      if (text == null) return null;
      String hex = text.strip();
      if (hex.startsWith("#")) hex = hex.substring(1);
      if (hex.length() == 3) {
         hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
      }
      if (hex.length() != 6 && hex.length() != 8) return null;
      for (int i = 0; i < hex.length(); i++) {
         char c = hex.charAt(i);
         if (!(c >= '0' && c <= '9' || c >= 'A' && c <= 'F' || c >= 'a' && c <= 'f')) return null;
      }
      long bits = Long.parseLong(hex, 16);
      int alpha = opaque ? 255 : hex.length() == 8 ? (int)(bits >>> 24) : Math.clamp(currentAlpha, 0, 255);
      return new Color((int)(bits >> 16) & 255, (int)(bits >> 8) & 255, (int)bits & 255, alpha);
   }

   static String format(Color color, boolean opaque) {
      return "#" + HEX.toHexDigits(Integer.toUnsignedLong(color.getRGB()), opaque ? 6 : 8);
   }
}
