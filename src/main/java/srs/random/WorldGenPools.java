package srs.random;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** The two biome swap modes: the game generates each new area as another biome instead of swapping blocks. */
    public static final String BIOMES = "biomes";
    public static final String ALL_BIOMES = "allbiomes";

    public static boolean biomeMode() {
        String m = SRS.settings().worldGenMode;
        return active() && (BIOMES.equals(m) || ALL_BIOMES.equals(m));
    }

    public static boolean blockMode() {
        return active() && !biomeMode();
    }

    public static boolean dungeonsActive() {
        return blockMode() && SRS.settings().worldGenDungeons;
    }

    public static boolean incursionsActive() {
        return blockMode() && SRS.settings().worldGenIncursions;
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
                    || isProtectedObject(object) || hasSideEffects(object)) continue;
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
        out.add("Dungeon e Templo: " + (SRS.settings().worldGenDungeons ? "sim" : "nao"));
        out.add("Incursoes: " + (SRS.settings().worldGenIncursions ? "sim" : "nao"));
        if ("total".equalsIgnoreCase(SRS.settings().worldGenMode)) out.add("Densidade de objetos: " + SRS.settings().worldGenDensity);
        out.addAll(BiomeSwap.spoilerLines());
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

    /**
     * Ladders, entrances and exits (their classes or subclasses; LadderUpObject is package-private, hence names):
     * never swapped nor drawn, and the 8 blocks around them are cleared so the arrival is walkable.
     */
    private static final Set<String> ENTRANCE_CLASSES = new HashSet<>(Arrays.asList(
            "necesse.level.gameObject.LadderDownObject", "necesse.level.gameObject.LadderUpObject",
            "necesse.level.gameObject.DungeonEntranceObject", "necesse.level.gameObject.DungeonExitObject",
            "necesse.level.gameObject.TempleEntranceObject", "necesse.level.gameObject.TempleExitObject",
            "necesse.level.gameObject.TrialEntranceObject", "necesse.level.gameObject.TrialExitObject"));
    /** Boss altars and pedestals, settlement flags and teleporters: never swapped nor drawn, no cleared ring. */
    private static final Set<String> PROTECTED_CLASSES = new HashSet<>(Arrays.asList(
            "necesse.level.gameObject.FallenAltarObject", "necesse.level.gameObject.TemplePedestalObject",
            "necesse.level.gameObject.ChieftainsPedestalObject", "necesse.level.gameObject.happinessObject.SageAndGritPedestalObject",
            "necesse.level.gameObject.AncientTotemObject", "necesse.level.gameObject.SettlementFlagObject",
            "necesse.level.gameObject.HomestoneObject", "necesse.level.gameObject.WaystoneObject",
            "necesse.level.gameObject.TeleportationStoneObject"));
    /**
     * Never drawn: their object entity reaches past their tile (banners of war/peace change mob spawns around them,
     * and war prints a debug line every tick; the challengers banner changes settlement raids), or they spawn a boss
     * or a mob of their own (queen spider egg, ascended pylon, mimic chest, training dummy).
     */
    private static final Set<String> SIDE_EFFECT_CLASSES = new HashSet<>(Arrays.asList(
            "necesse.level.gameObject.BannerOfWarObject", "necesse.level.gameObject.BannerOfPeaceObject",
            "necesse.level.gameObject.ChallengersBannerObject", "necesse.level.gameObject.RoyalEggObject",
            "necesse.level.gameObject.AscendedPylonObject", "necesse.level.gameObject.container.MimicStorageBoxInventoryObject",
            "necesse.level.gameObject.TrainingDummyObject"));

    private static boolean hasClass(GameObject object, Set<String> names) {
        for (Class<?> c = object == null ? null : object.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (names.contains(c.getName())) return true;
        }
        return false;
    }

    /** Class names in the lists above that don't exist in this game version (the self test reports them). */
    public static List<String> unknownClassNames() {
        List<String> out = new ArrayList<>();
        Set<String> all = new java.util.TreeSet<>(ENTRANCE_CLASSES);
        all.addAll(PROTECTED_CLASSES);
        all.addAll(SIDE_EFFECT_CLASSES);
        for (String name : all) {
            try {
                Class.forName(name, false, GameObject.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                out.add(name);
            }
        }
        return out;
    }

    /** A ladder, entrance or exit: a safe point centre. */
    public static boolean isEntrance(GameObject object) {
        return hasClass(object, ENTRANCE_CLASSES);
    }

    /** Ladders, entrances, exits, boss altars and pedestals and the like: never swapped nor drawn. */
    public static boolean isProtectedObject(GameObject object) {
        return hasClass(object, ENTRANCE_CLASSES) || hasClass(object, PROTECTED_CLASSES);
    }

    /** Objects left out of the pool for their side effects (see {@link #SIDE_EFFECT_CLASSES}). */
    public static boolean hasSideEffects(GameObject object) {
        return hasClass(object, SIDE_EFFECT_CLASSES);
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
