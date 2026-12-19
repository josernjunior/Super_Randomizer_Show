package srs.random;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.TileRegistry;
import necesse.inventory.item.toolItem.ToolType;
import necesse.inventory.lootTable.LootTable;
import necesse.inventory.lootTable.LootTablePresets;
import necesse.level.gameObject.GameObject;
import necesse.level.gameObject.container.InventoryObject;
import necesse.level.gameTile.GameTile;
import srs.core.SRS;
import srs.core.Spoiler;

/**
 * Feature 19: the tiles and objects the world generation randomizer may place, split into categories.
 * Everything is sorted by string ID, never by registry ID, so the same seed gives the same choices on every mod list.
 */
public final class WorldGenPools {

    private static final Pattern BAD_TILE = Pattern.compile(".*(empty|void|ascended|deathsdomain|trial|incursion|debug).*");
    private static final Pattern PROTECTED = Pattern.compile(".*(altar|pedestal|urn|portal|settlementflag|waystone|homestone|teleport).*");
    private static final Pattern CHEST = Pattern.compile(".*(chest|storagebox|crate|barrel|coffin)$");

    private static final Comparator<GameTile> TILE_ORDER = Comparator.comparing(GameTile::getStringID);
    private static final Comparator<GameObject> OBJECT_ORDER = Comparator.comparing(GameObject::getStringID);

    private static List<GameTile> tiles = Collections.emptyList();
    private static List<GameObject> objects = Collections.emptyList();
    private static List<LootTable> chestLoot = Collections.emptyList();
    private static final Map<String, List<GameTile>> tilesByCategory = new HashMap<>();
    private static final Map<String, List<GameObject>> objectsByCategory = new HashMap<>();
    private static final Map<String, String> tileCategories = new HashMap<>();
    private static final Map<String, String> objectCategories = new HashMap<>();
    private static List<GameObject> walls = Collections.emptyList();

    private WorldGenPools() {
    }

    public static boolean active() {
        return SRS.settings().worldGen;
    }

    public static void build() {
        tilesByCategory.clear();
        objectsByCategory.clear();
        tileCategories.clear();
        objectCategories.clear();

        List<GameTile> allTiles = new ArrayList<>();
        for (GameTile tile : TileRegistry.getTiles()) {
            if (tile == null || tile.getID() == TileRegistry.emptyID || BAD_TILE.matcher(tile.getStringID()).matches()) continue;
            allTiles.add(tile);
        }
        allTiles.sort(TILE_ORDER);
        for (GameTile tile : allTiles) {
            String c = computeTileCategory(tile);
            tileCategories.put(tile.getStringID(), c);
            tilesByCategory.computeIfAbsent(c, k -> new ArrayList<>()).add(tile);
        }
        tiles = Collections.unmodifiableList(allTiles);
        freeze(tilesByCategory);

        List<GameObject> allObjects = new ArrayList<>();
        for (GameObject object : ObjectRegistry.getObjects()) {
            if (object == null || object.getID() == 0) continue;
            if (object.isMultiTile() || object.toolType == ToolType.UNBREAKABLE || object.isIncursionExtractionObject
                    || isProtectedObject(object)) continue;
            allObjects.add(object);
        }
        allObjects.sort(OBJECT_ORDER);
        for (GameObject object : allObjects) {
            String c = computeObjectCategory(object);
            objectCategories.put(object.getStringID(), c);
            objectsByCategory.computeIfAbsent(c, k -> new ArrayList<>()).add(object);
        }
        objects = Collections.unmodifiableList(allObjects);
        freeze(objectsByCategory);

        List<GameObject> w = new ArrayList<>(objects("walls"));
        w.addAll(objects("rocks"));
        w.sort(OBJECT_ORDER);
        walls = Collections.unmodifiableList(w);

        TreeMap<String, LootTable> loot = new TreeMap<>();
        for (Field f : LootTablePresets.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || !LootTable.class.isAssignableFrom(f.getType()) || !f.getName().endsWith("Chest")) continue;
            try {
                Object v = f.get(null);
                if (v != null) loot.put(f.getName(), (LootTable) v);
            } catch (IllegalAccessException ignored) {
            }
        }
        chestLoot = Collections.unmodifiableList(new ArrayList<>(loot.values()));

        if (active()) writeSpoiler(loot);
    }

    private static <T> void freeze(Map<String, List<T>> map) {
        for (Map.Entry<String, List<T>> e : map.entrySet()) e.setValue(Collections.unmodifiableList(e.getValue()));
    }

    private static void writeSpoiler(TreeMap<String, LootTable> loot) {
        List<String> out = Spoiler.section("19 - Mundo (modo " + SRS.settings().worldGenMode + ")");
        if ("total".equalsIgnoreCase(SRS.settings().worldGenMode)) out.add("Densidade de objetos: " + SRS.settings().worldGenDensity);
        out.add(tiles.size() + " chaos: " + counts(tilesByCategory));
        out.add(objects.size() + " objetos: " + counts(objectsByCategory));
        out.add("Tabelas de bau (" + loot.size() + "): " + String.join(", ", loot.keySet()));
    }

    private static <T> String counts(Map<String, List<T>> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<T>> e : new TreeMap<>(map).entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(" ").append(e.getValue().size());
        }
        return sb.toString();
    }

    public static List<GameTile> tiles() {
        return tiles;
    }

    public static List<GameTile> tiles(String category) {
        List<GameTile> l = tilesByCategory.get(category);
        return l == null ? Collections.<GameTile>emptyList() : l;
    }

    public static List<GameObject> objects() {
        return objects;
    }

    public static List<GameObject> objects(String category) {
        List<GameObject> l = objectsByCategory.get(category);
        return l == null ? Collections.<GameObject>emptyList() : l;
    }

    public static List<GameObject> walls() {
        return walls;
    }

    /** Category of a tile ("liquid", "floor" or "terrain"), null when outside the pool. */
    public static String tileCategory(GameTile tile) {
        return tile == null ? null : tileCategories.get(tile.getStringID());
    }

    /** Category of an object, null when outside the pool. */
    public static String objectCategory(GameObject object) {
        return object == null ? null : objectCategories.get(object.getStringID());
    }

    /** Ladders, entrances, exits, altars, pedestals and the like: never swapped nor drawn. */
    public static boolean isProtectedObject(GameObject object) {
        if (object == null) return false;
        String cls = object.getClass().getSimpleName();
        return cls.contains("Ladder") || cls.contains("Entrance") || cls.contains("Exit") || PROTECTED.matcher(object.getStringID()).matches();
    }

    /** Storage the player can open: crates and the explosive barrel match the name but have no inventory. */
    public static boolean isChest(GameObject object) {
        return object instanceof InventoryObject && CHEST.matcher(object.getStringID()).matches();
    }

    public static List<LootTable> chestLoot() {
        return chestLoot;
    }

    private static String computeTileCategory(GameTile tile) {
        if (tile.isLiquid) return "liquid";
        return "floors".equals(VisualGroups.tileGroup(tile.getStringID())) ? "floor" : "terrain";
    }

    private static String computeObjectCategory(GameObject o) {
        String id = o.getStringID();
        if (isChest(o)) return "chests";
        if (id.contains("sign")) return "signs";
        if (o.isRock || o.isOre) return "rocks";
        if (o.isWall || o.isFence) return "walls";
        if (o.isTree) return "trees";
        if (o.isGrass || o.isSeed) return "plants";
        return VisualGroups.objectGroup(id);
    }
}
