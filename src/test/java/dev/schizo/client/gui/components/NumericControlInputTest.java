package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NumericControlInputTest {
   @Test void numericDisplayPreservesActualStoragePrecision() {
      assertEquals("12", NumericControlInput.display(12));
      assertEquals("0.1", NumericControlInput.display(0.1F));
      assertEquals("0.0", NumericControlInput.display(0.0));
      for (double value : new double[]{0.000001, -0.000000003, Double.MIN_VALUE, Double.MAX_VALUE, 0.123456789}) {
         assertEquals(value, Double.parseDouble(NumericControlInput.display(value)), 0D);
      }
      for (float value : new float[]{0.000001F, Float.MIN_VALUE, Float.MAX_VALUE, 0.1234567F}) {
         assertEquals(value, Float.parseFloat(NumericControlInput.display(value)), 0F);
      }
   }

   @Test void numericLabelReservesSpaceForValueBeforeName() {
      assertEquals(56F, NumericControlInput.labelWidth(100F, 40F));
      assertEquals(0F, NumericControlInput.labelWidth(30F, 40F));
      assertEquals(0F, NumericControlInput.labelWidth(30F, Float.NaN));
      assertEquals(0F, NumericControlInput.labelWidth(-10F, 4F));
      assertEquals(0F, NumericControlInput.labelWidth(10F, -4F));
   }

   @Test void boundaryLabelsShareWidthButExactNumbersKeepPriority() {
      assertEquals(100F, NumericControlInput.valueBudget(100F, 90F, false));
      assertEquals(48F, NumericControlInput.valueBudget(100F, 90F, true));
      assertEquals(86F, NumericControlInput.valueBudget(100F, 10F, true));
      assertEquals(100F, NumericControlInput.labelWidth(100F, 0F));
      assertEquals(0F, NumericControlInput.valueBudget(Float.NaN, 30F, false));
      assertEquals(0F, NumericControlInput.valueBudget(-1F, 30F, true));
      for (int width = 20; width <= 180; width++) {
         for (int name = 1; name <= 200; name++) {
            float budget = NumericControlInput.valueBudget(width, name, true);
            assertTrue(NumericControlInput.labelWidth(width, budget) >= Math.min(name, (width - 4F) / 2F));
            assertEquals(width, NumericControlInput.valueBudget(width, name, false));
         }
      }
   }

   @Test void integerDragAlwaysYieldsAWholeNumberIncludingNegativeRanges() {
      for(int i=-100;i<=1100;i++) {
         double result=NumericControlInput.slider(i/10.0,0,100,-20,31,true);
         assertTrue(result>=-20&&result<=31);
         assertEquals(Math.rint(result),result);
      }
      assertEquals(-20,NumericControlInput.slider(-1,0,100,-20,31,true),0);
      assertEquals(31,NumericControlInput.slider(101,0,100,-20,31,true),0);
      assertEquals(2,NumericControlInput.slider(50,0,100,0,3,true),0);
   }

   @Test void fractionalSliderRetainsExactEndpointsAndBoundedSteps() {
      assertEquals(0.03,NumericControlInput.slider(0,0,100,0.03,1.07,false),0);
      assertEquals(1.07,NumericControlInput.slider(100,0,100,0.03,1.07,false),0);
      assertEquals(0.6,NumericControlInput.slider(52,0,100,0,1.2,false),1e-9);
      assertEquals(-0.5,NumericControlInput.slider(25,0,100,-1,1,false),1e-9);
   }

   @Test void narrowFractionalRangesKeepUsableIntermediateValues() {
      assertEquals(0.01, NumericControlInput.slider(0, 0, 100, 0.01, 0.09, false), 0);
      assertEquals(0.03, NumericControlInput.slider(25, 0, 100, 0.01, 0.09, false), 1e-12);
      assertEquals(0.05, NumericControlInput.slider(50, 0, 100, 0.01, 0.09, false), 1e-12);
      assertEquals(0.07, NumericControlInput.slider(75, 0, 100, 0.01, 0.09, false), 1e-12);
      assertEquals(0.09, NumericControlInput.slider(100, 0, 100, 0.01, 0.09, false), 0);
      assertEquals(-0.005, NumericControlInput.slider(50, 0, 100, -0.009, -0.001, false), 1e-12);
      assertEquals(5.005, NumericControlInput.slider(50, 0, 100, 5.001, 5.009, false), 1e-12);
      assertEquals(5e-310, NumericControlInput.slider(50, 0, 100, 0, 1e-309, false), 1e-320);
   }

   @Test void numericDraftSupportsReplacementSelectionAndScientificNotation() {
      var draft = new LegacyTextDraft("12.0");
      draft.selectAll();
      assertTrue(NumericControlInput.insertDraft(draft, "0,025"));
      assertEquals("0.025", draft.text());
      draft.home();
      assertTrue(NumericControlInput.insertDraft(draft, "-"));
      assertEquals("-0.025", draft.text());
      draft.end();
      assertTrue(NumericControlInput.insertDraft(draft, "e-2"));
      assertEquals(-0.00025, NumericControlInput.parse(draft.text(), -1, 1, false), 1e-12);
      assertFalse(NumericControlInput.insertDraft(draft, "."));
      assertFalse(NumericControlInput.insertDraft(draft, "invalid"));
      assertEquals("-0.025e-2", draft.text());
   }

   @Test void numericDraftRejectsOversizeOrMultilinePasteWithoutDeletingSelection() {
      var draft = new LegacyTextDraft("4");
      draft.selectAll();
      assertFalse(NumericControlInput.insertDraft(draft, "9".repeat(49)));
      assertFalse(NumericControlInput.insertDraft(draft, "1\n2"));
      assertTrue(draft.hasSelection());
      assertEquals("4", draft.text());
      assertTrue(NumericControlInput.insertDraft(draft, "3"));
      assertEquals("3", draft.text());
   }

   @Test void numericEditorPointerSelectionCanReplaceAValidSubrange() {
      var draft = new LegacyTextDraft("12.34");
      int start = TextEditorGeometry.caretAt(draft.text(), 25, text -> text.codePointCount(0, text.length()) * 10);
      int end = TextEditorGeometry.caretAt(draft.text(), 45, text -> text.codePointCount(0, text.length()) * 10);
      draft.moveTo(start, false);
      draft.moveTo(end, true);
      assertEquals("34", draft.selectedText());
      assertTrue(NumericControlInput.insertDraft(draft, "7"));
      assertEquals(12.7, NumericControlInput.parse(draft.text(), 0, 100, false), 1e-12);
   }

   @Test void numericSelectionRemainsIntactWhenPointerMeasurementFails() {
      var draft = new LegacyTextDraft("12.34");
      draft.moveTo(3, false);
      draft.moveTo(5, true);
      int offset = TextEditorGeometry.caretAt(draft.text(), 15D, s -> Double.NaN, -1);
      assertEquals(-1, offset);
      if (offset >= 0) draft.moveTo(offset, false);
      assertEquals("34", draft.selectedText());
      assertFalse(TextEditorGeometry.shouldSampleRelease(120D, 10D, 120D));
      assertFalse(TextEditorGeometry.shouldSampleRelease(121D, Double.NaN, 120D));
      assertTrue(TextEditorGeometry.shouldSampleRelease(121D, 10D, 120D));
   }

   @Test void narrowSliderIsMonotonicAndBounded() {
      double previous = -0.025;
      for (int i = 0; i <= 100; i++) {
         double value = NumericControlInput.slider(i, 0, 100, -0.025, 0.045, false);
         assertTrue(value >= previous && value >= -0.025 && value <= 0.045);
         previous = value;
      }
   }

   @Test void rejectsInvalidTextAndNonFiniteOrDegenerateGeometry() {
      assertNull(NumericControlInput.parse("1.5",0,10,true));
      assertNull(NumericControlInput.parse("NaN",0,10,false));
      assertNull(NumericControlInput.parse("Infinity",0,10,false));
      assertNull(NumericControlInput.parse("11",0,10,true));
      assertNull(NumericControlInput.parse("--1",-10,10,false));
      assertEquals(1.0,NumericControlInput.parse(" 1.0 ",0,10,true),0);
      assertTrue(Double.isNaN(NumericControlInput.slider(0,0,0,0,10,false)));
      assertTrue(Double.isNaN(NumericControlInput.slider(Double.NaN,0,20,0,10,false)));
      assertTrue(Double.isNaN(NumericControlInput.slider(0,0,20,1,1,false)));
   }

   @Test void floatEditorAcceptsDisplayedBoundsAtStoragePrecision() {
      assertEquals((double)0.1F, NumericControlInput.parseForStorage("0.1", 0.1F, 0.7F, 0.3F), 0D);
      assertEquals((double)0.7F, NumericControlInput.parseForStorage("0.7", 0.1F, 0.7F, 0.3F), 0D);
      assertEquals((double)0.35F, NumericControlInput.parseForStorage("0.35", 0.1F, 0.7F, 0.3F), 0D);
      assertNull(NumericControlInput.parseForStorage("0.09", 0.1F, 0.7F, 0.3F));
      assertNull(NumericControlInput.parseForStorage("0.71", 0.1F, 0.7F, 0.3F));
      assertNull(NumericControlInput.parseForStorage("1e40", 0F, Float.MAX_VALUE, 1F));
      assertNull(NumericControlInput.parseForStorage("NaN", 0F, 1F, 0.5F));
      assertNull(NumericControlInput.parseForStorage(null, 0F, 1F, 0.5F));
      assertNull(NumericControlInput.parseForStorage("1.5", 0, 10, 2));
      assertEquals(0.7D, NumericControlInput.parseForStorage("0.7", 0.1D, 0.7D, 0.3D), 0D);
   }

   @Test void integerEditorRejectsDecimalsThatRoundToWholeBinaryValues() {
      assertNull(NumericControlInput.parseForStorage("1.0000000000000001", -10, 10, 1));
      assertNull(NumericControlInput.parseForStorage("-1.0000000000000001", -10, 10, -1));
      assertNull(NumericControlInput.parseForStorage("2147483647.000000001", Integer.MIN_VALUE, Integer.MAX_VALUE, 0));
      assertNull(NumericControlInput.parseForStorage("1e-400", -10, 10, 0));
      assertNull(NumericControlInput.parseForStorage("2147483648", Integer.MIN_VALUE, Integer.MAX_VALUE, 0));
      assertEquals(1D, NumericControlInput.parseForStorage("1.000", -10, 10, 0), 0D);
      assertEquals(10D, NumericControlInput.parseForStorage("1e1", -10, 10, 0), 0D);
      assertEquals((double)Integer.MIN_VALUE, NumericControlInput.parseForStorage("-2147483648", Integer.MIN_VALUE, Integer.MAX_VALUE, 0), 0D);
   }

   @Test void sliderPressAndReleaseClampToTrackEndpoints() {
      assertEquals(0.0, NumericControlInput.slider(6, 6, 88, 0, 10, false));
      assertEquals(5.0, NumericControlInput.slider(50, 6, 88, 0, 10, false));
      assertEquals(10.0, NumericControlInput.slider(94, 6, 88, 0, 10, false));
      assertEquals(10.0, NumericControlInput.slider(150, 6, 88, 0, 10, false));
   }

   @Test void comparesAgainstActualStoragePrecision() {
      assertFalse(NumericControlInput.changesValue(0.1, 0.1F));
      assertTrue(NumericControlInput.changesValue(0.2, 0.1F));
      assertFalse(NumericControlInput.changesValue(2.0, 2));
      assertTrue(NumericControlInput.changesValue(3.0, 2));
      assertFalse(NumericControlInput.changesValue(Double.NaN, 2.0));
   }

   @Test void keyboardStepPreservesIntegerRangeAndClampsEndpoints() {
      assertEquals(6.0, NumericControlInput.keyboardStep(5, 0, 10, true, true));
      assertEquals(4.0, NumericControlInput.keyboardStep(5, 0, 10, true, false));
      assertEquals(10.0, NumericControlInput.keyboardStep(10, 0, 10, true, true));
      assertEquals(2.0, NumericControlInput.keyboardStep(1, 1.5, 5.5, true, false));
   }

   @Test void keyboardStepAdvancesAcrossAdjacentRepresentableValues() {
      float f = 1F, fNext = Math.nextUp(f);
      assertEquals((double)fNext, NumericControlInput.keyboardStepForStorage(f, f, fNext, true), 0D);
      assertEquals((double)f, NumericControlInput.keyboardStepForStorage(fNext, f, fNext, false), 0D);
      assertEquals((double)fNext, NumericControlInput.keyboardStepForStorage(fNext, f, fNext, true), 0D);
      double d = 1D, dNext = Math.nextUp(d);
      assertEquals(dNext, NumericControlInput.keyboardStepForStorage(d, d, dNext, true), 0D);
      assertEquals(d, NumericControlInput.keyboardStepForStorage(dNext, d, dNext, false), 0D);
      assertEquals(Double.MIN_VALUE, NumericControlInput.keyboardStepForStorage(0D, 0D, Double.MIN_VALUE, true), 0D);
      assertEquals(6D, NumericControlInput.keyboardStepForStorage(5, 0, 10, true), 0D);
      assertEquals(5.1D, NumericControlInput.keyboardStepForStorage(5D, 0D, 10D, true), 1e-8);
   }

   @Test void keyboardStepUsesOnePercentAndRejectsInvalidRanges() {
      assertEquals(5.1, NumericControlInput.keyboardStep(5, 0, 10, false, true), 1e-8);
      assertEquals(0.0, NumericControlInput.keyboardStep(0.01, 0, 10, false, false));
      assertTrue(Double.isNaN(NumericControlInput.keyboardStep(1, 10, 0, false, true)));
      assertTrue(Double.isNaN(NumericControlInput.keyboardStep(Double.NaN, 0, 10, false, true)));
   }
}
