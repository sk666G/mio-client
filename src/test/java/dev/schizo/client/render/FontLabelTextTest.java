package dev.schizo.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FontLabelTextTest {
   @Test
   void emptyAndSpaceOnlyLabelsAreSafe() {
      assertEquals("", FontLabelText.capitalize(""));
      assertEquals("", FontLabelText.capitalizeWords(""));
      assertEquals("", FontLabelText.capitalizeWords("    "));
   }

   @Test
   void repeatedSpacesAreNormalizedAndWordsRemainCapitalized() {
      assertEquals("Hello World", FontLabelText.capitalizeWords("  HELLO   wORLD  "));
      assertEquals("Performance Center", FontLabelText.capitalizeWords("performance center"));
   }

   @Test
   void supplementaryInitialCharacterIsNotSplit() {
      assertEquals("\uD801\uDC00abc", FontLabelText.capitalize("\uD801\uDC28ABC"));
      assertEquals("😀abc", FontLabelText.capitalize("😀ABC"));
   }

   @Test
   void labelCasingUsesRootLocale() {
      assertEquals("Title", FontLabelText.capitalize("TITLE"));
      assertEquals("Istanbul", FontLabelText.capitalize("ISTANBUL"));
   }
}
