package dev.schizo.client.gui.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Pure tooltip positioning math shared by client screens. */
final class ScreenTooltipLayout {
   private ScreenTooltipLayout() {
   }

   static float clampStart(float preferredStart, float extent, float viewportExtent) {
      if (!(extent > 0.0F) || !(viewportExtent > 0.0F)) {
         return preferredStart;
      }

      float maximumStart = Math.max(0.0F, viewportExtent - extent);
      return Math.max(0.0F, Math.min(preferredStart, maximumStart));
   }

   /** Smooth movement may trail the pointer, but placement must respect its actual position. */
   static float pointerStart(float pointer, float smoothed, float extent, float viewport,
                             float forwardGap, float backwardGap) {
      if (!Float.isFinite(extent) || !Float.isFinite(viewport) || extent <= 0F || viewport <= 0F) return 0F;
      if (!Float.isFinite(pointer)) pointer = 0F;
      pointer = Math.max(0F, Math.min(viewport, pointer));
      if (!Float.isFinite(smoothed)) smoothed = pointer;
      forwardGap = Float.isFinite(forwardGap) ? Math.max(0F, forwardGap) : 0F;
      backwardGap = Float.isFinite(backwardGap) ? Math.max(0F, backwardGap) : 0F;
      float after = viewport - pointer - forwardGap;
      float before = pointer - backwardGap;
      if (after >= extent || (before < extent && after >= before)) {
         return clampStart(Math.max(pointer, smoothed) + forwardGap, extent, viewport);
      }
      return clampStart(Math.min(pointer, smoothed) - backwardGap - extent, extent, viewport);
   }

   record Wrapped(List<String> lines, float width) {}

   /** Word-aware wrapping with code-point-safe hard breaks and bounded work. */
   static Wrapped wrap(String text, float maxWidth, int maxLines, ToDoubleFunction<String> measure) {
      if (text == null || text.isBlank() || !Float.isFinite(maxWidth) || maxWidth<=0 || maxLines<=0)
         return new Wrapped(List.of(),0F);
      int limit=Math.min(24,maxLines);
      boolean truncated=text.length()>4096;
      if(truncated) {
         int end=4096;
         if(Character.isHighSurrogate(text.charAt(end-1)) && Character.isLowSurrogate(text.charAt(end))) end--;
         text=text.substring(0,end);
      }
      var lines=new ArrayList<String>();
      String[] paragraphs=text.split("\\R",-1);
      outer: for(String paragraph:paragraphs) {
         if(lines.size()>=limit) { truncated=true; break; }
         String rest=paragraph.strip();
         if(rest.isEmpty()) { lines.add(""); continue; }
         while(!rest.isEmpty()) {
            if(lines.size()>=limit) { truncated=true; break outer; }
            int end=fitPrefix(rest,maxWidth,measure);
            if(end==0) { truncated=true; break outer; }
            int next=end;
            // A boundary immediately before whitespace already fits a complete word.
            if(end<rest.length() && !Character.isWhitespace(rest.codePointAt(end))) {
               for(int i=end;i>0;) {
                  int cp=rest.codePointBefore(i);
                  i-=Character.charCount(cp);
                  if(Character.isWhitespace(cp) && i>0) { end=i; next=i+Character.charCount(cp); break; }
               }
            }
            lines.add(rest.substring(0,end).stripTrailing());
            rest=rest.substring(next).stripLeading();
         }
      }
      double ellipsisWidth = truncated ? measuredWidth("…", measure) : Double.POSITIVE_INFINITY;
      if(truncated && ellipsisWidth<=maxWidth) {
         if(lines.size()<limit) lines.add("…");
         else {
            String last=lines.removeLast();
            float room=maxWidth-(float)ellipsisWidth;
            int end=fitPrefix(last,room,measure);
            String finalLine=last.substring(0,end).stripTrailing()+"…";
            lines.add(measuredWidth(finalLine,measure)<=maxWidth?finalLine:"…");
         }
      }
      float width=0F;
      for(String line:lines) {
         double measured = measuredWidth(line, measure);
         // Trimming or a dynamic font substitution can change the width after
         // fitting. Never submit non-finite or out-of-viewport geometry.
         if (measured > maxWidth) return new Wrapped(List.of(), 0F);
         width = Math.max(width, (float)measured);
      }
      return new Wrapped(List.copyOf(lines),width);
   }

   private static double measuredWidth(String text, ToDoubleFunction<String> measure) {
      double width = measure.applyAsDouble(text);
      return Double.isFinite(width) && width >= 0D ? width : Double.POSITIVE_INFINITY;
   }

   private static int fitPrefix(String text,float width,ToDoubleFunction<String> measure) {
      if(width<=0 || text.isEmpty()) return 0;
      if(measuredWidth(text,measure)<=width) return text.length();
      int low=0,high=text.codePointCount(0,text.length());
      while(low<high) {
         int mid=low+(high-low+1)/2;
         int end=text.offsetByCodePoints(0,mid);
         if(measuredWidth(text.substring(0,end),measure)<=width) low=mid;
         else high=mid-1;
      }
      return text.offsetByCodePoints(0,low);
   }
}
