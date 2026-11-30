package dev.schizo.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.schizo.client.settings.JsonConfigurable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import com.google.gson.JsonArray;

/** Detached layout state: loading/saving never constructs a Minecraft screen. */
public final class FloatingPanelPreferences implements JsonConfigurable {
   public static final FloatingPanelPreferences GLOBAL = new FloatingPanelPreferences();
   private static final int MAX_PANELS = 64;
   private Map<String, Position> positions = Map.of();
   private Set<String> collapsed = Set.of();
   private List<String> order = List.of();
   private record State(Map<String, Position> positions, Set<String> collapsed, List<String> order) {}

   public record Position(double x, double y) {
      public Position {
         if (!Double.isFinite(x) || !Double.isFinite(y) || x < 0 || x > 1 || y < 0 || y > 1)
            throw new IllegalArgumentException("Invalid normalized panel position");
      }

      public static Position capture(int x, int y, double spanX, double spanY) {
         return new Position(fraction(x, spanX), fraction(y, spanY));
      }

      public int restoreX(double span) { return coordinate(x, span); }
      public int restoreY(double span) { return coordinate(y, span); }

      private static double fraction(int coordinate, double span) {
         return Double.isFinite(span) && span > 0 ? Math.clamp(coordinate / span, 0.0, 1.0) : 0;
      }

      private static int coordinate(double fraction, double span) {
         if (!Double.isFinite(span) || span <= 0) return 0;
         long limit = (long)Math.floor(Math.min(Integer.MAX_VALUE, span));
         return (int)Math.clamp(Math.round(fraction * span), 0L, limit);
      }
   }

   public synchronized Position get(String id) { return this.positions.get(id); }

   public synchronized void put(String id, Position position) {
      requireId(id);
      java.util.Objects.requireNonNull(position);
      if (!this.positions.containsKey(id) && this.positions.size() >= MAX_PANELS)
         throw new IllegalStateException("Too many floating panels");
      var updated = new LinkedHashMap<>(this.positions);
      updated.put(id, position);
      this.positions = Map.copyOf(updated);
   }

   /**
    * Commit a completed drag and its stacking order together. An axis without
    * usable travel cannot express a new normalized position.
    */
   public synchronized void commitDrag(String id, int x, int y, double spanX, double spanY,
                                       List<String> stackOrder) {
      requireId(id);
      List<String> nextOrder = validateIds(stackOrder);
      if (!nextOrder.contains(id)) throw new IllegalArgumentException("Dragged panel missing from stack order");
      Position previous = this.positions.get(id);
      if (previous == null && this.positions.size() >= MAX_PANELS)
         throw new IllegalStateException("Too many floating panels");
      Position captured = Position.capture(x, y, spanX, spanY);
      Position next = new Position(
         Double.isFinite(spanX) && spanX >= 1 ? captured.x() : previous == null ? 0 : previous.x(),
         Double.isFinite(spanY) && spanY >= 1 ? captured.y() : previous == null ? 0 : previous.y());
      var updated = new LinkedHashMap<>(this.positions);
      updated.put(id, next);
      Map<String, Position> nextPositions = Map.copyOf(updated);
      this.positions = nextPositions;
      this.order = nextOrder;
   }

   public synchronized boolean isCollapsed(String id) { return this.collapsed.contains(id); }

   public synchronized void setCollapsed(String id, boolean value) {
      requireId(id);
      var next = new LinkedHashSet<>(this.collapsed);
      if (value) next.add(id); else next.remove(id);
      if (next.size() > MAX_PANELS) throw new IllegalArgumentException("Too many collapsed panels");
      this.collapsed = Set.copyOf(next);
   }

   public synchronized List<String> order() { return this.order; }

   public synchronized void setOrder(List<String> order) {
      this.order = validateIds(order);
   }

   public synchronized void clear() {
      this.positions = Map.of();
      this.collapsed = Set.of();
      this.order = List.of();
   }

   @Override public String getConfigName() { return "clickgui-layout.json"; }

   @Override public synchronized JsonElement toJson() {
      JsonObject root = new JsonObject();
      root.addProperty("version", 1);
      JsonObject panels = new JsonObject();
      this.positions.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
         JsonObject value = new JsonObject();
         value.addProperty("x", entry.getValue().x());
         value.addProperty("y", entry.getValue().y());
         panels.add(entry.getKey(), value);
      });
      root.add("panels", panels);
      JsonArray collapsed = new JsonArray();
      this.collapsed.stream().sorted().forEach(collapsed::add);
      root.add("collapsed", collapsed);
      JsonArray order = new JsonArray();
      this.order.forEach(order::add);
      root.add("order", order);
      return root;
   }

   @Override public void validateForLoad(JsonElement json) { decode(json); }

   @Override public synchronized void fromJson(JsonElement json) {
      State state = decode(json);
      this.positions = state.positions();
      this.collapsed = state.collapsed();
      this.order = state.order();
   }

   private static State decode(JsonElement json) {
      if (!(json instanceof JsonObject root) || !isVersionOne(root.get("version"))
         || !(root.get("panels") instanceof JsonObject panels) || panels.size() > MAX_PANELS)
         throw new IllegalArgumentException("Unsupported floating panel layout");
      var result = new LinkedHashMap<String, Position>();
      for (var entry : panels.entrySet()) {
         requireId(entry.getKey());
         if (!(entry.getValue() instanceof JsonObject value)) throw new IllegalArgumentException("Invalid panel entry");
         result.put(entry.getKey(), new Position(number(value.get("x")), number(value.get("y"))));
      }
      return new State(Map.copyOf(result), Set.copyOf(readIds(root, "collapsed")), readIds(root, "order"));
   }

   private static List<String> readIds(JsonObject root, String field) {
      if (!root.has(field)) return List.of(); // Earlier version-one documents.
      if (!(root.get(field) instanceof JsonArray values) || values.size() > MAX_PANELS)
         throw new IllegalArgumentException("Invalid panel " + field);
      var ids = new java.util.ArrayList<String>();
      for (JsonElement value : values) {
         if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Invalid panel " + field + " identifier");
         ids.add(value.getAsString());
      }
      return validateIds(ids);
   }

   private static List<String> validateIds(List<String> ids) {
      if (ids == null || ids.size() > MAX_PANELS) throw new IllegalArgumentException("Invalid panel identifiers");
      var unique = new LinkedHashSet<String>();
      for (String id : ids) {
         requireId(id);
         if (!unique.add(id)) throw new IllegalArgumentException("Duplicate panel identifier");
      }
      return List.copyOf(unique);
   }

   private static boolean isVersionOne(JsonElement value) {
      if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return false;
      try { return value.getAsBigDecimal().compareTo(java.math.BigDecimal.ONE) == 0; }
      catch (NumberFormatException failure) { return false; }
   }

   private static double number(JsonElement value) {
      if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
         throw new IllegalArgumentException("Expected numeric panel value");
      return value.getAsDouble();
   }

   private static void requireId(String id) {
      if (id == null || id.length() > 64 || !id.matches("[A-Z][A-Z0-9_]*"))
         throw new IllegalArgumentException("Invalid panel identifier");
   }
}
