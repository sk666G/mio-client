package dev.schizo.client.gui.screens;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.schizo.client.ClientAccess;
import dev.schizo.client.ClientContext;
import dev.schizo.client.gui.ScissorStack;
import dev.schizo.client.gui.UiMotionPolicy;
import dev.schizo.client.gui.components.ModuleComponent;
import dev.schizo.client.gui.panels.Panel;
import dev.schizo.client.gui.panels.ModuleCategoryPanel;
import dev.schizo.client.modules.Module;
import dev.schizo.client.modules.client.UIModule;
import dev.schizo.client.render.FontRenderer;
import dev.schizo.client.render.GuiDrawUtils;
import dev.schizo.client.render.GuiScaleUtils;
import dev.schizo.client.render.TextUtils;
import dev.schizo.client.utils.FloatAnimation;
import dev.schizo.mixin.EditBoxSelectionAccessor;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Independent full-viewport front end. The superclass supplies the existing
 * module controls, focus ownership, presets and screen contract, not the
 * dashboard layout or rendering.
 */
public final class RedDashboardScreen extends ClickGuiScreen {
   private static final Color MUTED = new Color(157,157,157), WHITE = new Color(243,243,243);
   private static final int BLACK=0xff090909, SURFACE=0xff151515, EDGE=0xff292929;
   private static final Function<Float,Float> EASE = t -> {
      float inverse=1F-t;
      return 1F-inverse*inverse*inverse*inverse;
   };
   private static final String[] TOOLS={"HUD","Performance","Profiles","Health","Appearance","Quick access"};
   private enum Filter {
      ALL("All"), ENABLED("Enabled"), FAVORITES("Saved");
      final String label;
      Filter(String label){this.label=label;}
      boolean accepts(boolean enabled,boolean favorite){return this==ALL || (this==ENABLED?enabled:favorite);}
   }
   private Filter filter=Filter.ALL;
   private final FloatAnimation filterSelection=new FloatAnimation();
   private boolean filterGeometryReady;
   private boolean filterGeometryHome;
   private int filterGeometryY;
   private record Entry(Module module, Panel panel, ModuleComponent component, String metadata) {}
   private static final class CardMotion {
      final FloatAnimation hover=new FloatAnimation(), enabled=new FloatAnimation();
      CardMotion(boolean active) { enabled.setValue(active?1F:0F); }
   }

   private final List<Entry> index=new ArrayList<>();
   private List<Entry> results=List.of(), unfilteredResults=List.of();
   private final IdentityHashMap<Module,CardMotion> motions=new IdentityHashMap<>();
   private final DashboardText labels=new DashboardText("...");
   private final FloatAnimation searchFocus=new FloatAnimation();
   private final FloatAnimation[] toolHovers=java.util.stream.IntStream.range(0,TOOLS.length).mapToObj(i->new FloatAnimation()).toArray(FloatAnimation[]::new);
   private List<Entry> renderedCards;
   private float drawnPage;
   private long statsAt;
   private int enabledCount, favoriteCount;
   private final FloatAnimation opening=new FloatAnimation(), navigation=new FloatAnimation(),
      page=new FloatAnimation(), scroll=new FloatAnimation();
   private RedDashboardLayout layout;
   private Panel category, detailPanel;
   private Entry detail;
   private String query="";
   private int scrollTarget, drawnScroll;
   private boolean rendered;

   private static long duration(long millis) {
      float speed=UIModule.INSTANCE==null?1F:UIModule.INSTANCE.getAnimationSpeed();
      if(!Float.isFinite(speed)||speed<=0F) speed=1F;
      return Math.max(1L,Math.round(millis/(double)speed));
   }
   private static Color accent() {
      return UIModule.INSTANCE==null?Color.RED:UIModule.INSTANCE.colorSetting.getValue();
   }
   private static boolean controlDown() {
      long window=ClientAccess.schizoMinecraft.getWindow().handle();
      return GLFW.glfwGetKey(window,GLFW.GLFW_KEY_LEFT_CONTROL)==GLFW.GLFW_PRESS
         || GLFW.glfwGetKey(window,GLFW.GLFW_KEY_RIGHT_CONTROL)==GLFW.GLFW_PRESS;
   }
   @Override protected boolean usesLegacyDecorations() { return false; }
   @Override protected boolean isPanelVisible(Panel panel) { return panel==detailPanel; }
   @Override protected boolean canDragPanel(Panel panel) { return false; }
   @Override public boolean acceptsModuleRow(Module module) { return detail==null || detail.module()==module; }
   @Override public String getNormalizedSearchQuery() { return detailPanel==null?query:""; }
   @Override public String getSelectedPanelName() { return category==null?"Home":category.getName(); }
   public Module getDetailsModule() { return detail==null?null:detail.module(); }

   @Override protected float resolveGuiScale(float preferred) {
      if(GuiScaleUtils.isAdvancedUiScaleLoaded()) return preferred;
      var window=ClientAccess.schizoMinecraft.getWindow();
      double base=GuiScaleUtils.calculateScaleMultiplier(1F);
      float fitted=ClickGuiLayout.fitScale(preferred,window.getGuiScaledWidth(),base,440);
      return ClickGuiLayout.fitScale(fitted,window.getGuiScaledHeight(),base,300);
   }
   @Override public void resetPanelPositions() {
      // Also called during the superclass constructor.
      layout=null;
      rendered=false;
      renderedCards=null;
   }
   @Override public void open() {
      if(ClientAccess.schizoMinecraft.screen==this) return;
      clearDetails();
      category=null;
      filter=Filter.ALL;
      query="";
      if(searchBox!=null) searchBox.setValue("");
      super.open();
   }
   @Override public void init() {
      String previousQuery=searchBox==null?"":searchBox.getValue();
      Entry previousDetail=detail;
      Panel previousCategory=category;
      super.init();
      layout=null;
      rendered=false;
      filterGeometryReady=false;
      rebuildIndex();
      clearDetails();
      category=getPanels().contains(previousCategory)?previousCategory:null;
      query="";
      searchBox.setResponder(this::searchChanged);
      searchBox.setValue(previousQuery);
      refreshResults(true);
      if(previousDetail!=null) for(Entry entry:index) {
         if(entry.module()==previousDetail.module()) {showDetails(entry);break;}
      }
      opening.setValue(0F);
      opening.setTarget(1F,duration(290));
   }
   @Override public float getTransitionOpacity() {
      if(UiMotionPolicy.isReducedMotion()) opening.setValue(closing?0F:1F);
      return opening.getValue(EASE);
   }
   @Override public void closeWithTransition() {
      if(closing) return;
      closing=true; // The UI disable callback may reenter this method.
      setEditingSetting(null);
      if(detailPanel!=null) detailPanel.cancelInput();
      opening.setTarget(0F,duration(230));
      if(!(getParentScreen() instanceof ClickGuiScreen) && UIModule.INSTANCE.isToggled()) UIModule.INSTANCE.disable();
      if(ClientContext.configurationManager!=null) ClientContext.configurationManager.saveAsyncSnapshot();
   }
   @Override public void tick() {
      if(!closing) {
         if(filter!=Filter.ALL && detailPanel==null) {
            // Compare against the cached search/category result, without fuzzy matching
            // or allocating new lists on every tick.
            int matched=0;
            boolean changed=false;
            for(Entry entry:unfilteredResults) {
               if(!filter.accepts(entry.module().isToggled(),favorite(entry.module()))) continue;
               if(matched>=results.size() || results.get(matched)!=entry){changed=true;break;}
               matched++;
            }
            if(changed||matched!=results.size())applyFilter(false);
         }
         return;
      }
      if(getTransitionOpacity()>0F) return;
      var parent=getParentScreen();
      setParentScreen(null);
      if(parent==null) super.onClose();
      else ClientAccess.schizoMinecraft.setScreen(parent);
   }
   private void rebuildIndex() {
      index.clear();
      motions.clear();
      for(Panel panel:getPanels()) for(var child:panel.children) {
         if(child instanceof ModuleComponent component) {
            Module module=component.getModule();
            StringBuilder metadata=new StringBuilder(Objects.toString(module.getDescription(),""));
            for(String alias:module.getAliases()) metadata.append(' ').append(alias);
            for(var setting:module.getSettings()) metadata.append(' ').append(setting.getName()).append(' ').append(setting.getConfigName());
            index.add(new Entry(module,panel,component,metadata.toString()));
         }
      }
      index.sort(Comparator.comparing(e->e.module().getName(),String.CASE_INSENSITIVE_ORDER));
   }
   private boolean favorite(Module module) {
      var prefs=ClientContext.modulePreferencesRegistry;
      return prefs!=null && prefs.isFavorite(module);
   }
   private boolean home() { return category==null && query.isEmpty() && detailPanel==null; }
   private void searchChanged(String text) {
      query=TextUtils.normalizeKeyboardLayout(text).strip();
      clearDetails();
      refreshResults(true);
      if(!query.isBlank() && !unfilteredResults.isEmpty()) category=unfilteredResults.getFirst().panel();
   }
   private void refreshResults(boolean restartMotion) {
      List<Entry> next=new ArrayList<>();
      for(Entry entry:index) {
         if(!query.isBlank()) {
            if(PaletteMatcher.matchesModule(entry.module().getName(),entry.metadata(),query)) next.add(entry);
         } else if(category==null || entry.panel()==category) next.add(entry);
      }
      if(!query.isBlank()) next.sort(Comparator.comparingInt((Entry e)->PaletteMatcher.score(e.module().getName(),e.metadata(),query))
         .thenComparing(e->e.module().getName(),String.CASE_INSENSITIVE_ORDER));
      else if(category==null) next.sort(Comparator.comparing((Entry e)->!favorite(e.module()))
         .thenComparing(e->e.module().getName(),String.CASE_INSENSITIVE_ORDER));
      unfilteredResults=List.copyOf(next);
      applyFilter(restartMotion);
   }
   private void applyFilter(boolean restartMotion) {
      results=filter==Filter.ALL?unfilteredResults:unfilteredResults.stream()
         .filter(entry->filter.accepts(entry.module().isToggled(),favorite(entry.module()))).toList();
      renderedCards=null;
      statsAt=0L;
      if(restartMotion) {
         scrollTarget=drawnScroll=0;
         scroll.setValue(0F);
         page.setValue(0F);
         page.setTarget(1F,duration(360));
      } else if(layout!=null) {
         scrollTarget=Math.min(scrollTarget,layout.maxScroll(results.size(),home()));
         scroll.setTarget(scrollTarget,duration(160));
      }
   }
   private void clearDetails() {
      if(detailPanel!=null) detailPanel.cancelInput();
      setEditingSetting(null);
      if(detail!=null) {
         detail.component().setOpen(false);
         openModuleComponents.remove(detail.component());
      }
      detail=null;
      detailPanel=null;
      renderedCards=null;
   }
   private void selectCategory(Panel panel) {
      clearDetails();
      if(searchBox!=null) searchBox.setValue("");
      category=panel;
      filter=Filter.ALL;
      query="";
      if(panel!=null && !(panel instanceof ModuleCategoryPanel)) {
         detailPanel=panel;
         panel.setExpanded(true);
         panel.resetScroll();
      }
      refreshResults(true);
   }
   private void showDetails(Entry entry) {
      clearDetails();
      setFocused(null);
      searchBox.setFocused(false);
      category=entry.panel();
      detailPanel=entry.panel();
      detail=entry;
      detailPanel.setExpanded(true);
      entry.component().setOpen(true);
      openModuleComponents.remove(entry.component());
      openModuleComponents.add(entry.component());
      detailPanel.resetScroll();
      entry.component().startSearchHighlight();
      if(layout!=null && layout.usable()) placeDetail();
   }
   private void placeDetail() {
      if(detailPanel==null) return;
      var area=layout.details();
      detailPanel.setDockedGeometry(area.x(),area.y(),area.w(),area.h());
   }
   @Override public boolean revealModule(Module module) {
      if(module==null || searchBox==null) return false;
      for(Entry entry:index) if(entry.module()==module) {
         filter=Filter.ALL;
         searchBox.setValue(module.getName());
         showDetails(entry);
         return true;
      }
      return false;
   }
   private void ensureLayout() {
      if(category!=null&&!getPanels().contains(category)) selectCategory(null);
      RedDashboardLayout next=new RedDashboardLayout(GuiScaleUtils.getScaledWidth(),GuiScaleUtils.getScaledHeight(),
         getPanels().size()+1,FontRenderer.INSTANCE.getHeight(),RedDashboardMotion.openingOffset(getTransitionOpacity()));
      boolean resized=!next.sameSize(layout);
      layout=next;
      if(resized) {
         renderedCards=null;
         filterGeometryReady=false;
         navigation.setValue(layout.tab(Math.max(0,getPanels().indexOf(category)+1)).x());
         scrollTarget=Math.min(scrollTarget,layout.maxScroll(results.size(),home()));
         scroll.setValue(scrollTarget);
      }
      if(layout.usable()) placeDetail();
   }
   private static int mix(int from,int to,float t) {
      t=Math.max(0F,Math.min(1F,t));
      int result=0;
      for(int shift=0;shift<=24;shift+=8) {
         int a=(from>>>shift)&255,b=(to>>>shift)&255;
         result|=Math.round(a+(b-a)*t)<<shift;
      }
      return result;
   }
   private static int opaque(Color color) { return 0xff000000|(color.getRGB()&0xffffff); }
   private static int tinted(Color color,int alpha) { return (alpha<<24)|(color.getRGB()&0xffffff); }
   private static void rounded(PoseStack pose,int x,int y,int w,int h,int color) {
      if(w<7||h<7) {
         if(w>0&&h>0) GuiDrawUtils.fillRect(pose,x,y,x+w,y+h,color);
         return;
      }
      GuiDrawUtils.fillRect(pose,x,y+3,x+w,y+h-3,color);
      GuiDrawUtils.fillRect(pose,x+1,y+1,x+w-1,y+3,color);
      GuiDrawUtils.fillRect(pose,x+1,y+h-3,x+w-1,y+h-1,color);
      GuiDrawUtils.fillRect(pose,x+3,y,x+w-3,y+1,color);
      GuiDrawUtils.fillRect(pose,x+3,y+h-1,x+w-3,y+h,color);
   }
   private static void rounded(PoseStack pose,RedDashboardLayout.Rect r,int color) {
      rounded(pose,r.x(),r.y(),r.w(),r.h(),color);
   }
   private void text(PoseStack pose,String value,float x,float y,float available,Color color) {
      var font=FontRenderer.INSTANCE;
      var fit=labels.fit(value,available,font::getWidth);
      if(!fit.text().isEmpty()) font.drawWithoutShadow(pose,fit.text(),x,y,color);
   }
   private void centered(PoseStack pose,String value,RedDashboardLayout.Rect r,Color color) {
      var font=FontRenderer.INSTANCE;
      var fit=labels.fit(value,Math.max(0,r.w()-8),font::getWidth);
      if(!fit.text().isEmpty()) font.drawWithoutShadow(pose,fit.text(),
         (float)r.centerX()-fit.width()/2F,(float)r.centerY()-font.getHeight()/2F,color);
   }
   private void large(PoseStack pose,String value,float x,float y,float available,Color color,float scale) {
      pose.pushPose();
      try {
         pose.translate(x,y,0F);
         pose.scale(scale,scale,1F);
         text(pose,value,0F,0F,available/scale,color);
      } finally {pose.popPose();}
   }
   @Override public void renderBackgroundOverlay(PoseStack pose) {
      ensureLayout();
      labels.begin(FontRenderer.INSTANCE.measurementIdentity(),System.nanoTime());
      Color red=accent();
      GuiDrawUtils.fillRect(pose,0,0,layout.width(),layout.height(),0xc0000000);
      var frame=layout.frame();
      rounded(pose,frame.x()-2,frame.y()+3,frame.w()+4,frame.h(),0x80000000);
      rounded(pose,frame,mix(EDGE,opaque(red),0.37F));
      rounded(pose,frame.x()+1,frame.y()+1,frame.w()-2,frame.h()-2,BLACK);
      if(frame.w()>10&&frame.h()>12) {
         GuiDrawUtils.fillVerticalGradient(pose,frame.x()+2,frame.y()+5,frame.w()-4,
            Math.max(1,frame.h()/3),mix(BLACK,opaque(red),0.09F),BLACK);
         GuiDrawUtils.fillHorizontalGradient(pose,frame.x()+7,frame.y()+1,frame.w()-14,1,
            opaque(red),tinted(red,15));
      }
      if(!layout.usable()) {
         GuiDrawUtils.flush();
         text(pose,"Reduce GUI scale to use Schizo",8,12,layout.width()-16,WHITE);
         return;
      }
      var search=layout.search();
      searchFocus.setTarget(searchBox!=null&&searchBox.isFocused(),duration(170));
      rounded(pose,search,mix(EDGE,opaque(red),searchFocus.getValue(EASE)*0.82F));
      rounded(pose,search.x()+1,search.y()+1,search.w()-2,search.h()-2,SURFACE);
      int active=Math.max(0,getPanels().indexOf(category)+1);
      var tab=layout.tab(active);
      navigation.setTarget(tab.x(),duration(190));
      int navX=Math.round(navigation.getValue(EASE));
      rounded(pose,navX,layout.navY(),tab.w(),tab.h(),tinted(red,47));
      GuiDrawUtils.fillRect(pose,navX+4,tab.bottom()-3,navX+tab.w()-4,tab.bottom()-1,opaque(red));
      GuiDrawUtils.fillRect(pose,layout.left(),tab.bottom()+3,layout.right(),tab.bottom()+4,EDGE);
      GuiDrawUtils.fillRect(pose,layout.left(),layout.toolY()-5,layout.right(),layout.toolY()-4,EDGE);
      int logoX=layout.left()+18;
      rounded(pose,layout.left(),layout.logoY()+1,12,Math.max(14,layout.lineHeight()+5),opaque(red));
      GuiDrawUtils.fillRect(pose,layout.left()+3,layout.logoY()+4,layout.left()+9,layout.logoY()+6,0xffeeeeee);
      GuiDrawUtils.fillRect(pose,layout.left()+3,layout.logoY()+8,layout.left()+9,layout.logoY()+10,0xffeeeeee);
      GuiDrawUtils.flush();
      large(pose,"SCHIZO",logoX,layout.logoY(),search.x()-logoX-8,WHITE,1.7F);
      text(pose,"CONTROL INTERFACE",layout.left(),layout.logoSubtitleY(),search.x()-layout.left()-8,red);
      for(int i=0;i<=getPanels().size();i++) {
         String name=i==0?"Home":getPanels().get(i-1).getName();
         var rect=layout.tab(i);
         if(FontRenderer.INSTANCE.getWidth(name)>rect.w()-8&&name.equalsIgnoreCase("Movement"))name="Move";
         centered(pose,name,rect,i==active?WHITE:MUTED);
      }
      GuiDrawUtils.flush();
   }
   private void drawSearch(PoseStack pose) {
      var r=layout.search();
      var font=FontRenderer.INSTANCE;
      String value=searchBox.getValue();
      if(value.isEmpty()&&!searchBox.isFocused()) {
         text(pose,"Search modules / Ctrl+F",r.x()+8,r.y()+(r.h()-font.getHeight())/2F,r.w()-16,MUTED);
         return;
      }
      var selection=ClickGuiSearchText.selection(value.length(),searchBox.getCursorPosition(),
         ((EditBoxSelectionAccessor)searchBox).schizo$getSelectionAnchor());
      int start=0,end=value.length(),caret=selection.caret();
      float available=Math.max(1,r.w()-30);
      while(start<caret&&font.getWidth(value.substring(start,caret))>available-3) start++;
      while(end>caret&&font.getWidth(value.substring(start,end))>available) end--;
      float x=r.x()+8,y=r.y()+(r.h()-font.getHeight())/2F;
      if(searchBox.isFocused()&&selection.start()!=selection.end()) {
         int a=Math.max(start,Math.min(end,selection.start())),b=Math.max(start,Math.min(end,selection.end()));
         GuiDrawUtils.fillRect(pose,x+font.getWidth(value.substring(start,a)),y-1,
            x+font.getWidth(value.substring(start,b)),y+font.getHeight()+1,tinted(accent(),100));
         GuiDrawUtils.flush();
      }
      text(pose,value.substring(start,end),x,y,available,WHITE);
      if(searchBox.isFocused()&&selection.start()==selection.end()
         &&(UiMotionPolicy.isReducedMotion()||(System.nanoTime()/500_000_000L)%2==0)) {
         float cx=x+font.getWidth(value.substring(start,Math.min(caret,end)));
         GuiDrawUtils.fillRect(pose,cx,y,cx+1,y+font.getHeight(),opaque(accent()));
      }
      if(!value.isEmpty()) text(pose,"X",r.right()-15,y,12,MUTED);
   }
   private void drawHome(PoseStack pose) {
      int x=layout.left(),y=layout.contentY(),w=layout.span(),h=layout.heroHeight();
      rounded(pose,x,y,w,h,mix(SURFACE,opaque(accent()),0.08F));
      GuiDrawUtils.fillRect(pose,x,y+7,x+2,y+h-7,opaque(accent()));
      GuiDrawUtils.flush();
      long now=System.nanoTime();
      if(statsAt==0L||now-statsAt>=180_000_000L){
         enabledCount=favoriteCount=0;
         for(Entry e:index){if(e.module().isToggled())enabledCount++;if(favorite(e.module()))favoriteCount++;}
         statsAt=now;
      }
      String name=ClientAccess.schizoMinecraft.getUser().getName();
      large(pose,"Welcome back, "+name,x+10,y+5,w-20,WHITE,1.5F);
      int statsY=y+7+(int)Math.ceil(layout.lineHeight()*1.5)+2;
      text(pose,index.size()+" modules  /  "+enabledCount+" enabled  /  "+favoriteCount+" favorites",x+10,statsY,w-20,MUTED);
      GuiDrawUtils.flush();
   }
   private void drawFilters(PoseStack pose,int mx,int my) {
      boolean isHome=home();
      var selected=layout.filter(filter.ordinal(),isHome);
      if(!filterGeometryReady||filterGeometryHome!=isHome||filterGeometryY!=selected.y()) {
         filterSelection.setValue(selected.x());
         filterGeometryReady=true;
         filterGeometryHome=isHome;
         filterGeometryY=selected.y();
      }
      filterSelection.setTarget(selected.x(),duration(180));
      int selectedX=Math.round(filterSelection.getValue(EASE));
      for(int i=0;i<RedDashboardLayout.FILTERS;i++) {
         var r=layout.filter(i,isHome);
         rounded(pose,r,r.contains(mx,my)?0xff282828:SURFACE);
      }
      rounded(pose,selectedX,selected.y(),selected.w(),selected.h(),mix(SURFACE,opaque(accent()),0.27F));
      GuiDrawUtils.fillRect(pose,selectedX+3,selected.bottom()-2,selectedX+selected.w()-3,selected.bottom()-1,opaque(accent()));
      GuiDrawUtils.flush();
      for(Filter option:Filter.values()) {
         var r=layout.filter(option.ordinal(),isHome);
         String label=option.label;
         if(option==Filter.FAVORITES&&FontRenderer.INSTANCE.getWidth("Favorites")<=r.w()-8)label="Favorites";
         centered(pose,label,r,option==filter?WHITE:MUTED);
      }
      String title=isHome?"MODULES":query.isBlank()?getSelectedPanelName():"Search results";
      text(pose,title+"  /  "+results.size(),layout.left(),selected.y()+(selected.h()-layout.lineHeight())/2F,
         layout.filter(0,isHome).x()-layout.left()-6,WHITE);
      GuiDrawUtils.flush();
   }
   private float reveal(int index) {
      return RedDashboardMotion.reveal(drawnPage,index,layout.columns(),drawnScroll,layout.stride());
   }
   private RedDashboardLayout.Rect visibleCard(int index) {
      return layout.card(index,drawnScroll,RedDashboardMotion.offset(reveal(index)),home());
   }
   private static Color faded(Color color,float amount) {
      int alpha=Math.round(color.getAlpha()*Math.max(0F,Math.min(1F,amount)));
      return alpha==color.getAlpha()?color:new Color(color.getRed(),color.getGreen(),color.getBlue(),alpha);
   }
   private void bookmark(PoseStack pose,RedDashboardLayout.Rect r,boolean selected,float visible) {
      int x=(int)r.centerX()-4,y=(int)r.centerY()-5;
      int c=tinted(selected?accent():MUTED,Math.round(255*visible));
      GuiDrawUtils.fillRect(pose,x,y,x+8,y+1,c);
      GuiDrawUtils.fillRect(pose,x,y+1,x+1,y+10,c);
      GuiDrawUtils.fillRect(pose,x+7,y+1,x+8,y+10,c);
      GuiDrawUtils.fillRect(pose,x+1,y+8,x+3,y+9,c);
      GuiDrawUtils.fillRect(pose,x+3,y+7,x+5,y+8,c);
      GuiDrawUtils.fillRect(pose,x+5,y+8,x+7,y+9,c);
      if(selected)GuiDrawUtils.fillRect(pose,x+1,y+1,x+7,y+7,c);
   }
   private void drawCardSurface(PoseStack pose,Entry entry,RedDashboardLayout.Rect r,int mx,int my,boolean hoverable,float visible) {
      Module module=entry.module();
      CardMotion motion=motions.computeIfAbsent(module,m->new CardMotion(m.isToggled()));
      boolean hover=hoverable&&r.contains(mx,my);
      motion.hover.setTarget(hover,duration(130));
      motion.enabled.setTarget(module.isToggled(),duration(210));
      float hovered=motion.hover.getValue(EASE),enabled=motion.enabled.getValue(EASE);
      Color red=accent();
      int edge=mix(EDGE,opaque(red),Math.max(hovered*0.52F,enabled*0.73F));
      int surface=mix(mix(SURFACE,0xff252525,hovered),opaque(red),enabled*0.07F);
      rounded(pose,r,mix(BLACK,edge,visible));
      rounded(pose,r.x()+1,r.y()+1,r.w()-2,r.h()-2,mix(BLACK,surface,visible));
      if(enabled>0F)GuiDrawUtils.fillRect(pose,r.x()+1,r.y()+8,r.x()+3,r.bottom()-8,tinted(red,Math.round(220*enabled*visible)));
      var settings=layout.settings(r);
      int sx=r.x()+8,sy=(int)settings.centerY()-6;
      rounded(pose,sx,sy,26,13,mix(BLACK,mix(0xff3d3d3d,opaque(red),enabled),visible));
      rounded(pose,sx+2+Math.round(12*enabled),sy+2,9,9,mix(BLACK,0xfff0f0f0,visible));
      rounded(pose,settings,mix(BLACK,mix(0xff202020,0xff333333,hovered),visible));
      bookmark(pose,layout.favorite(r),favorite(module),visible);
   }
   private void drawCardLabels(PoseStack pose,Entry entry,RedDashboardLayout.Rect r,float visible) {
      Module module=entry.module();
      var settings=layout.settings(r);
      int sx=r.x()+8, line=layout.lineHeight();
      text(pose,module.getName(),r.x()+8,r.y()+5,layout.favorite(r).x()-r.x()-12,faded(WHITE,visible));
      text(pose,Objects.toString(module.getDescription(),""),r.x()+8,r.y()+7+line,r.w()-16,faded(MUTED,visible));
      text(pose,module.isToggled()?"ON":"OFF",sx+31,(float)settings.centerY()-line/2F,
         Math.max(0,settings.x()-sx-35),faded(module.isToggled()?accent():MUTED,visible));
      centered(pose,"Settings",settings,faded(WHITE,visible));
   }
   private void drawCards(PoseStack pose,int mx,int my) {
      boolean home=home();
      var area=layout.list(home);
      if(area.h()<=0)return;
      int max=layout.maxScroll(results.size(),home);
      scrollTarget=Math.max(0,Math.min(max,scrollTarget));
      scroll.setTarget(scrollTarget,duration(210));
      drawnScroll=Math.max(0,Math.min(max,Math.round(scroll.getValue(EASE))));
      drawnPage=page.getValue();
      renderedCards=null;
      if(results.isEmpty()) {
         String message=filter==Filter.FAVORITES?"No saved modules. Bookmark a card to add it.":filter==Filter.ENABLED?"No enabled modules match.":"No matching modules";
         text(pose,message,area.x()+5,area.y()+8,area.w()-10,MUTED);
         return;
      }
      int first=Math.max(0,(drawnScroll-13-layout.stride())/layout.stride())*layout.columns();
      GuiDrawUtils.flush();
      ScissorStack.pushIntersection(area.x(),area.y(),area.w(),area.h());
      try {
         int end=first;
         for(int i=first;i<results.size();i++) {
            var r=visibleCard(i);
            if(r.y()>=area.bottom()&&i%layout.columns()==0)break;
            end=i+1;
            if(r.bottom()>area.y()&&r.y()<area.bottom())drawCardSurface(pose,results.get(i),r,mx,my,area.contains(mx,my),reveal(i));
         }
         // Batch all card surfaces, then all text, without per-card flushes.
         GuiDrawUtils.flush();
         for(int i=first;i<end;i++) {
            var r=visibleCard(i);
            if(r.bottom()>area.y()&&r.y()<area.bottom())drawCardLabels(pose,results.get(i),r,reveal(i));
         }
      } finally {
         try {GuiDrawUtils.flush();} finally {ScissorStack.pop();}
      }
      renderedCards=results;
      if(max>0) {
         int thumb=Math.min(area.h(),Math.max(14,area.h()*area.h()/(area.h()+max)));
         int ty=area.y()+Math.round((area.h()-thumb)*(drawnScroll/(float)max));
         GuiDrawUtils.fillRect(pose,area.right()-2,ty,area.right(),ty+thumb,tinted(accent(),180));
      }
   }
   @Override public void renderContents(GuiGraphics graphics,PoseStack pose,int mx,int my,float partialTick) {
      if(layout==null||!layout.usable()||searchBox==null)return;
      drawSearch(pose);
      if(detailPanel!=null) {
         rounded(pose,layout.back(),0xff282828);
         GuiDrawUtils.flush();
         centered(pose,"< Back",layout.back(),WHITE);
         String title=detail==null?detailPanel.getName():detail.module().getName()+" / Settings";
         text(pose,title,layout.back().right()+10,layout.contentY()+5,layout.span()-84,WHITE);
      } else {
         if(home()) drawHome(pose);
         drawFilters(pose,mx,my);
         drawCards(pose,mx,my);
      }
      for(int i=0;i<TOOLS.length;i++) {
         var r=layout.tool(i);
         toolHovers[i].setTarget(r.contains(mx,my),duration(145));
         rounded(pose,r,mix(SURFACE,opaque(accent()),toolHovers[i].getValue(EASE)*0.29F));
      }
      GuiDrawUtils.flush();
      for(int i=0;i<TOOLS.length;i++) {
         var r=layout.tool(i);
         String name=TOOLS[i];
         if(FontRenderer.INSTANCE.getWidth(name)>r.w()-8) {
            if(i==1)name="Perf";
            else if(i==5)name="Quick";
         }
         centered(pose,name,r,r.contains(mx,my)?WHITE:MUTED);
      }
      GuiDrawUtils.flush();
      rendered=true;
   }
   private Entry hitCard(double mx,double my) {
      if(!rendered||renderedCards!=results||layout==null||detailPanel!=null||!layout.list(home()).contains(mx,my))return null;
      for(int i=0;i<results.size();i++) {
         var r=visibleCard(i);
         if(r.contains(mx,my)&&reveal(i)>=0.2F)return results.get(i);
         if(r.y()>=layout.listBottom()&&i%layout.columns()==0)break;
      }
      return null;
   }
   @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
      if(closing||!rendered)return true;
      super.mouseClicked(event,doubleClick);
      return true;
   }
   @Override public void onMouseClick(double mx,double my,int button) {
      if(layout==null||!layout.usable()||closing)return;
      if(button==0) {
         for(int i=0;i<=getPanels().size();i++)if(layout.tab(i).contains(mx,my)) {
            selectCategory(i==0?null:getPanels().get(i-1));return;
         }
         if(layout.search().contains(mx,my)) {
            setEditingSetting(null);
            if(mx>=layout.search().right()-23&&!searchBox.getValue().isEmpty())searchBox.setValue("");
            else setInitialFocus(searchBox);
            return;
         }
         for(int i=0;i<TOOLS.length;i++)if(layout.tool(i).contains(mx,my)){openTool(i);return;}
         if(detailPanel==null) for(Filter option:Filter.values()) {
            if(layout.filter(option.ordinal(),home()).contains(mx,my)) {
               if(filter!=option){filter=option;applyFilter(true);}
               return;
            }
         }
         if(detailPanel!=null&&layout.back().contains(mx,my)) {
            clearDetails();refreshResults(true);return;
         }
      }
      if(detailPanel!=null) {
         if(button==GLFW.GLFW_MOUSE_BUTTON_MIDDLE&&detail!=null&&layout.details().contains(mx,my)) {
            setEditingSetting(null);
            ClientAccess.schizoMinecraft.setScreen(new ModuleInspectorScreen(this,detail.module()));
         }
         return;
      }
      Entry hit=hitCard(mx,my);
      if(hit==null)return;
      var r=visibleCard(results.indexOf(hit));
      if(button==GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
         ClientAccess.schizoMinecraft.setScreen(new ModuleInspectorScreen(this,hit.module()));
      } else if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT||(button==0&&layout.settings(r).contains(mx,my))) {
         showDetails(hit);
      } else if(button==0&&layout.favorite(r).contains(mx,my)) {
         var prefs=ClientContext.modulePreferencesRegistry;
         if(prefs!=null){prefs.toggleFavorite(hit.module());refreshResults(false);}
      } else if(button==0) {hit.module().toggle();statsAt=0L;if(filter==Filter.ENABLED)applyFilter(false); }
   }
   private void openTool(int tool) {
      setEditingSetting(null);
      if(detailPanel!=null)detailPanel.cancelInput();
      switch(tool) {
         case 0 -> openChild(ClientContext.getHudEditor());
         case 1 -> openChild(new PerformanceCenterScreen());
         case 2 -> ClientAccess.schizoMinecraft.setScreen(new ExpeditionScreen(this,2));
         case 3 -> ClientAccess.schizoMinecraft.setScreen(new HealthCenterScreen(this));
         case 4 -> ClientAccess.schizoMinecraft.setScreen(new ThemeStudioScreen(this));
         case 5 -> ClientAccess.schizoMinecraft.setScreen(new QuickAccessScreen(this));
         default -> throw new IllegalArgumentException("Invalid tool");
      }
   }
   private void openChild(ClientScreen child) {
      child.setParentScreen(this);
      ClientAccess.schizoMinecraft.setScreen(child);
   }
   @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
      if(closing||layout==null||!layout.usable())return true;
      if(detailPanel!=null)return super.mouseScrolled(mx,my,horizontal,vertical);
      double scale=GuiScaleUtils.calculateScaleMultiplier(getGuiScale());
      if(Double.isFinite(vertical)&&vertical!=0&&layout.list(home()).contains(mx/scale,my/scale)) {
         scrollTarget=(int)Math.max(0,Math.min(layout.maxScroll(results.size(),home()),scrollTarget-vertical*40));
         scroll.setTarget(scrollTarget,duration(210));return true;
      }
      return false;
   }
   @Override public boolean keyPressed(KeyEvent event) {
      if(closing)return true;
      if(searchBox!=null&&searchBox.isFocused()) {
         if(event.key()==GLFW.GLFW_KEY_ESCAPE) {
            if(!searchBox.getValue().isEmpty())searchBox.setValue("");
            searchBox.setFocused(false);setFocused(null);
         } else if(event.key()==GLFW.GLFW_KEY_ENTER||event.key()==GLFW.GLFW_KEY_KP_ENTER) {
            if(!results.isEmpty())showDetails(results.getFirst());
         } else searchBox.keyPressed(event);
         return true;
      }
      if(getEditingSetting()!=null||getKeybindCapture()!=null)return super.keyPressed(event);
      if(event.key()==GLFW.GLFW_KEY_ESCAPE) {
         if(detailPanel!=null){clearDetails();refreshResults(true);}
         else if(!query.isEmpty())searchBox.setValue("");
         else closeWithTransition();
         return true;
      }
      if(event.key()==GLFW.GLFW_KEY_F&&controlDown()){setInitialFocus(searchBox);return true;}
      if(event.key()==GLFW.GLFW_KEY_K&&controlDown()){openChild(new CommandPaletteScreen());return true;}
      var bind=UIModule.INSTANCE.getKeybind();
      if(!bind.mouse()&&event.key()==bind.code()){closeWithTransition();return true;}
      return super.keyPressed(event);
   }
   // The tests click actual rendered geometry, not parallel mock controls.
   public double filterPointerX(int i){return layout.filter(i,home()).centerX();}
   public double filterPointerY(){return layout.filter(0,home()).centerY();}
   public int getVisibleModuleCount(){return results.size();}
   public double categoryPointerX(int i){return layout.tab(i+1).centerX();}
   public double categoryPointerY(){return layout.tab(0).centerY();}
   public double searchPointerX(){return layout.search().x()+15;}
   public double searchPointerY(){return layout.search().centerY();}
   public double modulePointerX(Module module){return moduleCard(module).x()+10;}
   public double modulePointerY(Module module){return moduleCard(module).centerY();}
   private RedDashboardLayout.Rect moduleCard(Module module) {
      for(int i=0;i<results.size();i++)if(results.get(i).module()==module) {
         if(renderedCards!=results)throw new IllegalStateException("Cards not yet rendered");
         var r=visibleCard(i);
         if(!layout.list(home()).contains(r.centerX(),r.centerY()))throw new IllegalStateException("Card outside viewport");
         return r;
      }
      throw new IllegalStateException("No visible card for module");
   }
   public double detailPointerX(){return layout.details().x()+12;}
   public double detailPointerY(){return layout.details().y()+detailPanel.getHeaderHeight()+6;}
   @Override public double studioToolX(int i){return layout.tool(i).centerX();}
   @Override public double studioToolY(){return layout.tool(0).centerY();}
}
