package dev.schizo.client.gui.screens;

import dev.schizo.client.managers.ConfigurationManager;
import dev.schizo.client.profiling.BenchmarkCapture;
import dev.schizo.client.profiling.BenchmarkSession;
import dev.schizo.client.profiling.BenchmarkStore;
import dev.schizo.client.profiling.JvmMemorySnapshot;
import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Opt-in capture and two durable, local comparison slots. */
public final class BenchmarkCenterScreen extends StudioScreen {
   private final Screen returnScreen;
   private final BenchmarkCapture capture = BenchmarkCapture.GLOBAL;
   private final BenchmarkStore store = new BenchmarkStore(ConfigurationManager.ROOT_DIRECTORY);
   private BenchmarkSession a, b;
   private boolean aUnreadable, bUnreadable;
   private JvmMemorySnapshot memory;
   private long refreshed;
   private String notice = "";
   private int left, top, panelWidth, graphY, graphHeight;
   private Button start, stop, saveA, saveB;
   private StudioViewportLayouts.Benchmark layout;
   private String detailA="A | Empty",detailB="B | Empty",memoryText="JVM heap: unavailable",graphLabel="";
   private String captureText="";
   private double graphMax=50;

   public BenchmarkCenterScreen(Screen parent) {
      super(Component.literal("Benchmarks"));
      this.returnScreen = parent;
   }

   @Override protected void init() {
      super.init();
      layout=StudioViewportLayouts.benchmark(width,height);
      panelWidth=layout.width();left=layout.left();top=layout.top();
      graphY=layout.graphY();graphHeight=layout.graphHeight();
      start=stop=saveA=saveB=null;
      if(layout.compact()) {
         button("Back",left,Math.max(0,height-23),panelWidth,this::onClose);
         return;
      }
      int buttonsY=layout.footerY();
      int w = Math.max(1, (panelWidth - 8) / 3);
      start = button("Capture 30s", left, buttonsY, w, () -> {
         if (minecraft.player == null) { notice = "Join a world to record gameplay."; return; }
         if (!capture.tryStart(System.nanoTime())) {
            notice = "Save or explicitly discard the previous capture before starting another.";
            refreshControls();
            return;
         }
         minecraft.setScreen(null);
      }).help("Record frame intervals during gameplay, then reopen this workspace.");
      stop = button("Finish", left + w + 4, buttonsY, w, () -> {
         if (capture.hasCompletedSession()) {
            BenchmarkSession pending = capture.finish();
            capture.discardCompleted(pending);
            notice = "Unsaved capture discarded.";
         } else {
            BenchmarkSession session = capture.finish();
            notice = session == null ? "No complete frame intervals recorded." : "Capture ready: " + session.frames() + " frames. Save A or B.";
         }
         refreshControls();
      }).help("Finish an active capture, or explicitly discard an unsaved completed capture.");
      button("Back", left + (w + 4) * 2, buttonsY, w, this::onClose);
      saveA = button("Save A", left, buttonsY + 22, w, () -> save(BenchmarkStore.Slot.A));
      saveB = button("Save B", left + w + 4, buttonsY + 22, w, () -> save(BenchmarkStore.Slot.B));
      button("Copy report", left + (w + 4) * 2, buttonsY + 22, w, () -> {
         minecraft.keyboardHandler.setClipboard("Schizo frame benchmarks (local)\n" + detailA
            + "\n" + detailB + "\n" + memoryLine() + "\n");
         notice = "Local report copied.";
      });
      loadSlots();
      refreshMemory();
      refreshControls();
   }

   private StudioButton button(String label, int x, int y, int w, Runnable action) {
      return trackResizeFocus("button:"+label,addRenderableWidget(new StudioButton(x,y,w,20,Component.literal(label),ignored->action.run())));
   }

   private void loadSlots() {
      a = b = null;
      aUnreadable = bUnreadable = false;
      StringBuilder failures = new StringBuilder();
      try {
         a = store.load(BenchmarkStore.Slot.A);
      } catch (IOException failure) {
         aUnreadable = true;
         failures.append("Slot A unreadable; original preserved.");
      }
      try {
         b = store.load(BenchmarkStore.Slot.B);
      } catch (IOException failure) {
         bUnreadable = true;
         if (failures.length() > 0) failures.append(' ');
         failures.append("Slot B unreadable; original preserved.");
      }
      notice = failures.toString();
      refreshComparison();
   }

   private void save(BenchmarkStore.Slot slot) {
      if (capture.isActive()) return;
      BenchmarkSession session = capture.finish();
      if (session == null) { notice = "No completed capture."; return; }
      try {
         store.save(slot, session);
         if (slot == BenchmarkStore.Slot.A) {
            a = session;
            aUnreadable = false;
         } else {
            b = session;
            bUnreadable = false;
         }
         capture.markSaved(session);
         refreshComparison();
         refreshControls();
         notice = "Saved slot " + slot + " (previous file backed up).";
      } catch (IOException failure) {
         notice = "Could not save slot " + slot + "; check local storage.";
      }
   }

   private void refreshControls() {
      if(start==null) return;
      boolean active = capture.isActive();
      boolean hasSamples = capture.hasSamples();
      captureText = active ? "Recording gameplay | " + capture.frameCount() + " frames"
         : hasSamples ? (capture.hasCompletedSession() ? "Capture ready to save or discard" : "Capture ready to finish or save")
         : capture.hasCapture() ? "No complete frame intervals recorded."
         : "Record in-world, then reopen Benchmarks to save.";
      start.active = !capture.hasCapture() && minecraft.player != null;
      stop.active = capture.hasUnfinishedCapture() || capture.hasCompletedSession();
      stop.setMessage(Component.literal(capture.hasCompletedSession() ? "Discard" : "Finish"));
      saveA.active = !active && hasSamples;
      saveB.active = saveA.active;
   }

   private void refreshMemory() {
      memory = JvmMemorySnapshot.capture();
      memoryText=memoryLine();
      refreshed = System.nanoTime();
   }

   @Override public void tick() {
      if(layout.compact()) return;
      refreshControls();
      if (System.nanoTime() - refreshed >= 1_000_000_000L) refreshMemory();
   }

   private String memoryLine() {
      if (memory == null) return "JVM heap: unavailable";
      return String.format(Locale.ROOT, "Heap: %d / %d MiB | GC: %s collections, %s ms cumulative",
         memory.usedBytes() / 1048576L, memory.maximumBytes() / 1048576L,
         memory.collections() < 0 ? "n/a" : Long.toString(memory.collections()),
         memory.collectionMillis() < 0 ? "n/a" : Long.toString(memory.collectionMillis()));
   }

   private static String detail(String slot, BenchmarkSession session) {
      if (session == null) return slot + " | Empty";
      return String.format(Locale.ROOT, "%s | %.1f FPS | p99 %.2f ms | max %.2f ms | %d hitches | %d frames / %.1fs measured",
         slot, session.averageFps(), session.p99Millis(), session.maxMillis(), session.hitches(), session.frames(), session.seconds());
   }

   private void refreshComparison() {
      detailA = aUnreadable ? "A | Unreadable (original file preserved)" : detail("A", a);
      detailB = bUnreadable ? "B | Unreadable (original file preserved)" : detail("B", b);
      graphMax = 50;
      if (a != null) for (Double sample : a.timeline()) if (sample != null) graphMax = Math.max(graphMax, sample);
      if (b != null) for (Double sample : b.timeline()) if (sample != null) graphMax = Math.max(graphMax, sample);
      graphLabel = String.format(Locale.ROOT, "30s timeline | mean ms / second | scale %.0f ms", graphMax);
   }

   private void line(GuiGraphics graphics, String value, int y, int color) {
      graphics.drawString(font, font.plainSubstrByWidth(value, Math.max(0, panelWidth - 16)), left + 8, y, color, false);
   }

   @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      StudioScreenTheme theme = StudioScreenTheme.current();
      graphics.fill(0, 0, width, height, theme.backdrop());
      if(layout.compact()) {
         line(graphics,"Reduce GUI scale to view benchmarks",top,0xffeeeeef);
         super.render(graphics,mouseX,mouseY,partialTick);
         return;
      }
      graphics.fill(left,top,left+panelWidth,layout.bottom(),theme.panel());
      graphics.fill(left, top, left + panelWidth, top + 2, theme.accent());
      dev.schizo.client.render.ClientEmblem.draw(graphics, left + 8, top + 5, 13, dev.schizo.client.render.ClientEmblem.PRIMARY);
      graphics.drawString(font, font.plainSubstrByWidth("BENCHMARK LAB", Math.max(0, panelWidth - 33)),
         left + 25, top + 8, theme.accent(), false);
      line(graphics,captureText,top+22,0xffa1a3af);
      line(graphics,detailA,top+37,theme.accent());
      line(graphics,detailB,top+50,0xffb8b9c7);
      line(graphics,memoryText,top+63,0xffa1a3af);
      line(graphics, notice.isEmpty() ? "Compare matching workloads. Over 50 ms = hitch." : notice, top + 76, 0xffa1a3af);
      if(graphHeight>0) drawGraph(graphics,theme);
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   private void drawGraph(GuiGraphics graphics, StudioScreenTheme theme) {
      int gx = left + 8, gw = Math.max(1, panelWidth - 16);
      graphics.fill(gx, graphY, gx + gw, graphY + graphHeight, theme.row());
      drawSeries(graphics,a,0,graphMax,gx,gw,theme.accent());
      drawSeries(graphics,b,1,graphMax,gx,gw,0xffa8a9b7);
      line(graphics,graphLabel,graphY+2,0xffeeeeef);
   }

   private void drawSeries(GuiGraphics graphics, BenchmarkSession session, int series, double max, int x, int w, int color) {
      if (session == null) return;
      int plotHeight = Math.max(1, graphHeight - 14);
      for (int i = 0; i < session.timeline().size(); i++) {
         Double sample = session.timeline().get(i);
         if (sample == null || sample <= 0) continue;
         double value = sample;
         int left = x + (2 * i + series) * w / 60;
         int right = x + (2 * i + series + 1) * w / 60;
         if (right <= left) continue;
         int bar = Math.max(1, (int)Math.round(value / max * plotHeight));
         graphics.fill(left, graphY + graphHeight - bar, right, graphY + graphHeight, color);
      }
   }

   @Override public void onClose() {
      if (returnScreen != null) returnToParent(returnScreen);
      else super.onClose();
   }

   @Override public boolean isPauseScreen() { return false; }
}
