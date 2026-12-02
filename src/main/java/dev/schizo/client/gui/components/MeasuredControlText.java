package dev.schizo.client.gui.components;

import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/** Fit a control label by measured width, preserving Unicode grapheme boundaries. */
final class MeasuredControlText {
   private static final int PREFIX_LIMIT = 4096;
   private static final Pattern GRAPHEME = Pattern.compile("\\X");
   private MeasuredControlText() {}

   static float scrollOverflow(float textWidth, float available) {
      if (!Float.isFinite(textWidth) || !Float.isFinite(available) || available <= 0F) return 0F;
      return Math.max(0F, textWidth - available);
   }

   static float clampScroll(float offset, float overflow) {
      if (!Float.isFinite(offset) || !Float.isFinite(overflow) || overflow <= 0F) return 0F;
      return Math.max(0F, Math.min(offset, overflow));
   }

   static String fit(String text,float available,ToDoubleFunction<String> measure) {
      return fit(text,available,measure,false);
   }

   static String fit(String text,float available,ToDoubleFunction<String> measure,boolean trimPrefix) {
      if(!Float.isFinite(available)||available<=0) return "";
      if(fits(text,available,measure)) return text;
      String suffix="...";
      if(!fits(suffix,available,measure)) return "";
      // Ordinary ASCII labels need neither a matcher nor a boundary array.
      int limit=Math.min(PREFIX_LIMIT,text.length());
      int[] boundaries=null;
      int count=limit;
      if(!asciiPrefix(text,limit)) {
         boundaries=new int[limit+1];
         count=0;
         var matcher=GRAPHEME.matcher(text);
         while(count<limit && matcher.find()) boundaries[++count]=matcher.end();
      }
      int low=0,high=count;
      while(low<high) {
         int mid=low+(high-low+1)/2;
         String prefix=text.substring(0,boundaries==null?mid:boundaries[mid]);
         String candidate=(trimPrefix?prefix.trim():prefix)+suffix;
         if(fits(candidate,available,measure)) low=mid;
         else high=mid-1;
      }
      String prefix=text.substring(0,boundaries==null?low:boundaries[low]);
      String result=(trimPrefix?prefix.trim():prefix)+suffix;
      // Font substitutions and kerning are not necessarily monotonic.
      return fits(result,available,measure)?result:suffix;
   }

   private static boolean asciiPrefix(String text,int limit) {
      // Inspect the next character too: it may extend the final grapheme at the cap.
      int end=limit<text.length()?limit+1:limit;
      for(int i=0;i<end;i++) {
         char c=text.charAt(i);
         if(c>127 || c=='\r' || c=='\n') return false;
      }
      return true;
   }

   private static boolean fits(String value,float width,ToDoubleFunction<String> measure) {
      double measured=measure.applyAsDouble(value);
      return Double.isFinite(measured)&&measured>=0&&measured<=width;
   }
}
