package dev.schizo.client.gui.components;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MeasuredControlTextTest {
   @Test void scrollingUsesVisibleLabelWidthAndClampsAfterResize() {
      assertEquals(40F, MeasuredControlText.scrollOverflow(120F, 80F));
      assertEquals(0F, MeasuredControlText.scrollOverflow(80F, 80F));
      assertEquals(0F, MeasuredControlText.scrollOverflow(40F, 80F));
      assertEquals(0F, MeasuredControlText.scrollOverflow(Float.NaN, 80F));
      assertEquals(0F, MeasuredControlText.scrollOverflow(120F, 0F));
      assertEquals(20F, MeasuredControlText.clampScroll(40F, 20F));
      assertEquals(0F, MeasuredControlText.clampScroll(-5F, 20F));
      assertEquals(0F, MeasuredControlText.clampScroll(Float.NaN, 20F));
      assertEquals(0F, MeasuredControlText.clampScroll(40F, 0F));
   }

   @Test void preservesWholeCodePointsAndFitsMeasuredWidth() {
      assertEquals("😀...",MeasuredControlText.fit("😀😀😀",5,String::length));
      assertEquals("",MeasuredControlText.fit("long",2,String::length));
      assertEquals("word",MeasuredControlText.fit("word",4,String::length));
      assertEquals("",MeasuredControlText.fit("word",Float.NaN,String::length));
   }

   @Test void clippingPreservesExtendedGraphemeClusters() {
      for(String cluster:new String[]{"e\u0301","🇧🇪","👍🏽","👩‍💻","\r\n"}) {
         String text=cluster.repeat(4);
         int narrow=cluster.length()+2;
         assertEquals("...",MeasuredControlText.fit(text,narrow,String::length));
         assertEquals(cluster+"...",MeasuredControlText.fit(text,cluster.length()+3,String::length));
      }
   }

   @Test void prefixCapDoesNotSplitCombiningSequence() {
      String text="a".repeat(4095)+"e\u0301"+"z".repeat(100);
      assertEquals("a".repeat(4095)+"...",MeasuredControlText.fit(text,4099,String::length));
      assertEquals("a".repeat(4095)+"e\u0301...",MeasuredControlText.fit(text,4100,String::length));
   }

   @Test void longLabelsRequireOnlyBoundedMeasurements() {
      var count=new java.util.concurrent.atomic.AtomicInteger();
      String fitted=MeasuredControlText.fit("a".repeat(10000),20,text->{count.incrementAndGet();return text.length();});
      assertEquals(20,fitted.length());
      assertTrue(fitted.endsWith("..."));
      assertTrue(count.get()<=17);
   }

   @Test void measuresActualCandidateRatherThanAssumingUniformCharacters() {
      java.util.function.ToDoubleFunction<String> width=text->text.codePoints().map(cp->cp=='W'?5:1).sum();
      assertEquals("W...",MeasuredControlText.fit("WWWWi",8,width));
      assertTrue(width.applyAsDouble(MeasuredControlText.fit("WWWWi",8,width))<=8);
   }
}
