package srs.random;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import necesse.engine.registries.IncursionPerksRegistry;
import necesse.engine.registries.ObjectLayerRegistry;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.TileRegistry;
import necesse.engine.util.GameRandom;
import necesse.engine.world.WorldEntity;
import necesse.entity.mobs.Mob;
import necesse.entity.objectEntity.ObjectEntity;
import necesse.entity.objectEntity.interfaces.OEInventory;
import necesse.inventory.Inventory;
import necesse.inventory.lootTable.LootTable;
import necesse.inventory.lootTable.presets.PaintingSelectionTable;
import necesse.level.gameObject.AscendedPylonObject;
import necesse.level.gameObject.DoorObject;
import necesse.level.gameObject.GameObject;
import necesse.level.gameTile.GameTile;
import necesse.level.maps.CaveLevel;
import necesse.level.maps.DeepCaveLevel;
import necesse.level.maps.IncursionLevel;
import necesse.level.maps.Level;
import necesse.level.maps.SurfaceLevel;
import necesse.level.maps.biomes.dungeon.DungeonArenaLevel;
import necesse.level.maps.biomes.dungeon.DungeonLevel;
import necesse.level.maps.biomes.temple.TempleArenaLevel;
import necesse.level.maps.biomes.temple.TempleLevel;
import necesse.level.maps.incursion.AltarData;
import necesse.level.maps.incursion.CrystalHollowIncursionLevel;
import necesse.level.maps.incursion.DesertDeepCaveIncursionLevel;
import necesse.level.maps.incursion.ForestDeepCaveIncursionLevel;
import necesse.level.maps.incursion.GraveyardIncursionLevel;
import necesse.level.maps.incursion.ScrapyardIncursionLevel;
import necesse.level.maps.incursion.SettlementRuinsIncursionLevel;
import necesse.level.maps.incursion.SlimeCaveIncursionLevel;
import necesse.level.maps.incursion.SnowDeepCaveIncursionLevel;
import necesse.level.maps.incursion.SpiderCastleIncursionLevel;
import necesse.level.maps.incursion.SwampDeepCaveIncursionLevel;
import necesse.level.maps.regionSystem.Region;
import srs.core.SRS;
import srs.core.SeedRandom;

/**
 * Feature 19: rewrites every newly generated region of the surface, cave and deep cave, block by block, right after
 * the game generated it (presets included) and before it is lit and sent to clients. Stage 2 ({@link #processLevel}):
 * a new Dungeon or Temple, whole, right after its generation. Stage 3 ({@link #processIncursion}): a new incursion,
 * whole, the same way.
 * <p>
 * The decisions ({@link #decideTile}, {@link #decideObject}) are pure: they only read the pools and a hash of the seed,
 * the level and the position, so the same block always becomes the same thing on any machine.
 */
public final class WorldGenRandomizer {

    public static final int SALT_TILE = 1;
    public static final int SALT_HAS_OBJECT = 2;
    public static final int SALT_OBJECT = 3;
    public static final int SALT_ROTATION = 4;
    public static final int SALT_LOOT = 5;
    public static final int SALT_LOOT_TABLE = 6;

    /** Self test only: while true, {@link #process} and {@link #processLevel} record what they read and kept. */
    public static volatile boolean debug;
    /** Self test only: block -> {original tile id, then the original object id of each layer (base first)}, for every region processed while {@link #debug}. */
    public static final Map<Point, int[]> lastOriginals = Collections.synchronizedMap(new HashMap<Point, int[]>());
    /** Self test only: blocks that were safe points or preserved (left out of the decisions). */
    public static final Set<Point> lastKept = Collections.synchronizedSet(new HashSet<Point>());
    /** Self test only: blocks left exactly as generated (protected, multi-tile, unknown objects, chests with items). */
    public static final Set<Point> lastPreserved = Collections.synchronizedSet(new HashSet<Point>());
    /**
     * Self test only: blocks whose drawn object was turned into air for being invalid there. The check goes block by
     * block, so it depends on the order for objects that need their neighbours (a tree can't stand beside a tree, a
     * window needs walls on two opposite sides): one may fall while it still had a neighbour that fell after it.
     */
    public static final Set<Point> lastInvalidated = Collections.synchronizedSet(new HashSet<Point>());
    /** Self test only: blocks the path repair ({@link #repairPaths}) put back as generated. */
    public static final Set<Point> lastRepaired = Collections.synchronizedSet(new HashSet<Point>());

    /** Errors in {@link #process} and {@link #processLevel} logged with their stack trace; later ones are only counted. */
    private static final int LOGGED_ERRORS = 3;
    /** The Temple shrine (TempleShrinePreset, 5x6) around its epic painting, which the preset puts at (2,2). */
    public static final int SHRINE_LEFT = 2, SHRINE_TOP = 2, SHRINE_WIDTH = 5, SHRINE_HEIGHT = 6;
    /**
     * Stage 3, outside the total chaos: the radius kept around an incursion's return portal (the game clears a circle
     * 30 wide there, 45 with the bigger arena perk, and the boss fight happens in it).
     */
    public static final int INCURSION_ARENA_RADIUS = 16, INCURSION_ARENA_RADIUS_BIG = 23;
    /** The incursion levels stage 3 processes, by exact class (the Moon and Sun arenas are left out). */
    private static final Set<Class<?>> INCURSION_LEVELS = new HashSet<>(Arrays.<Class<?>>asList(
            SlimeCaveIncursionLevel.class, GraveyardIncursionLevel.class, SpiderCastleIncursionLevel.class,
            ForestDeepCaveIncursionLevel.class, ScrapyardIncursionLevel.class, SnowDeepCaveIncursionLevel.class,
            SwampDeepCaveIncursionLevel.class, CrystalHollowIncursionLevel.class, DesertDeepCaveIncursionLevel.class,
            SettlementRuinsIncursionLevel.class));

    private static final AtomicInteger processed = new AtomicInteger();
    private static final AtomicInteger processedLevels = new AtomicInteger();
    private static final AtomicInteger processedIncursions = new AtomicInteger();
    private static final AtomicInteger errors = new AtomicInteger();
    private static final Map<String, List<GameObject>> tierPools = new ConcurrentHashMap<>();
    private static volatile List<GameTile> solidTiles;

    private WorldGenRandomizer() {
    }

    public static int processedRegions() {
        return processed.get();
    }

    /** Dungeons and Temples processed whole ({@link #processLevel}). */
    public static int processedLevels() {
        return processedLevels.get();
    }

    /** Incursions processed whole ({@link #processIncursion}). */
    public static int processedIncursions() {
        return processedIncursions.get();
    }

    /** Exceptions caught while processing a region or a level (it keeps whatever was written so far). */
    public static int errors() {
        return errors.get();
    }

    public static long levelKey(Level level) {
        return SeedRandom.mix(SRS.seed(), "worldgen:" + level.getIdentifier());
    }

    public static long tileHash(long levelKey, int tileX, int tileY, int salt) {
        long z = levelKey ^ ((long) tileX * 0x9E3779B97F4A7C15L) ^ ((long) tileY * 0xC2B2AE3D27D4EB4FL) ^ ((long) salt * 0xD6E8FEB86659FD93L);
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static int index(long hash, int size) {
        return (int) Math.floorMod(hash, (long) size);
    }

    private static double chance(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    private static String mode() {
        String m = SRS.settings().worldGenMode;
        return m == null ? "respectful" : m.toLowerCase(Locale.ROOT);
    }

    /** An original object that never changes outside the total chaos: protected, multi-tile or outside the pools. */
    private static boolean keepsObject(GameObject original) {
        return original != null && original.getID() != 0
                && (WorldGenPools.isProtectedObject(original) || original.isMultiTile() || WorldGenPools.objectCategory(original) == null);
    }

    /**
     * The tile a block gets. In the respectful mode it depends on the original object too: a block that had one never
     * becomes liquid, so the object drawn for it can stand there.
     */
    public static int decideTile(long levelKey, int tileX, int tileY, GameTile original, GameObject originalObject) {
        String mode = mode();
        int keep = original == null ? 0 : original.getID();
        if ("total".equals(mode)) return pickTile(WorldGenPools.tiles(), levelKey, tileX, tileY, keep);
        if ("walls".equals(mode) || keepsObject(originalObject)) return keep;
        if ("category".equals(mode)) {
            String c = WorldGenPools.tileCategory(original);
            return c == null ? keep : pickTile(WorldGenPools.tiles(c), levelKey, tileX, tileY, keep);
        }
        boolean hasObject = originalObject != null && originalObject.getID() != 0;
        return pickTile(hasObject ? solidTiles() : WorldGenPools.tiles(), levelKey, tileX, tileY, keep);
    }

    /** The base layer object a block gets (0 = air), before the validity check on its new tile. */
    public static int decideObject(long levelKey, int tileX, int tileY, GameObject original) {
        String mode = mode();
        int keep = original == null ? 0 : original.getID();
        if ("total".equals(mode)) {
            if (chance(tileHash(levelKey, tileX, tileY, SALT_HAS_OBJECT)) >= SRS.settings().worldGenDensity) return 0;
            return pickObject(WorldGenPools.objects(), levelKey, tileX, tileY, 0);
        }
        if (keep == 0 || keepsObject(original)) return keep;
        String c = WorldGenPools.objectCategory(original);
        float tier = ("rocks".equals(c) || "walls".equals(c)) ? original.toolTier : Float.NaN;
        if ("walls".equals(mode)) {
            if (!"rocks".equals(c) && !"walls".equals(c)) return keep;
            return pickObject(byTier("walls()", WorldGenPools.walls(), tier), levelKey, tileX, tileY, keep);
        }
        if ("category".equals(mode)) return pickObject(byTier(c, WorldGenPools.objects(c), tier), levelKey, tileX, tileY, keep);
        return pickObject(byTier("objects()", WorldGenPools.objects(), tier), levelKey, tileX, tileY, keep);
    }

    private static int pickTile(List<GameTile> pool, long levelKey, int tileX, int tileY, int fallback) {
        if (pool.isEmpty()) return fallback;
        return pool.get(index(tileHash(levelKey, tileX, tileY, SALT_TILE), pool.size())).getID();
    }

    private static int pickObject(List<GameObject> pool, long levelKey, int tileX, int tileY, int fallback) {
        if (pool.isEmpty()) return fallback;
        return pool.get(index(tileHash(levelKey, tileX, tileY, SALT_OBJECT), pool.size())).getID();
    }

    private static List<GameTile> solidTiles() {
        List<GameTile> s = solidTiles;
        if (s == null) {
            List<GameTile> out = new ArrayList<>();
            for (GameTile t : WorldGenPools.tiles()) {
                if (!"liquid".equals(WorldGenPools.tileCategory(t))) out.add(t);
            }
            s = Collections.unmodifiableList(out);
            solidTiles = s;
        }
        return s;
    }

    /** The pool without objects harder to mine than the original rock/wall (NaN = no limit). Kept in pool order. */
    private static List<GameObject> byTier(String name, List<GameObject> pool, float tier) {
        if (Float.isNaN(tier)) return pool;
        return tierPools.computeIfAbsent(name + "|" + tier, k -> {
            List<GameObject> out = new ArrayList<>();
            for (GameObject o : pool) {
                if (o.toolTier <= tier) out.add(o);
            }
            return Collections.unmodifiableList(out);
        });
    }

    /**
     * Called on exit of LadderDownObjectEntity.clearAndPlaceLadder (a player used a ladder and the game placed the
     * matching one): clears the objects and liquid around it that the generation may have left. Like vanilla, it never
     * clears protected objects, player-placed objects, objects that block a ladder exit (unbreakable ones included),
     * multi-tile objects (one missing piece would break the rest) or an object whose entity holds items.
     */
    public static void clearArrival(necesse.engine.network.server.Server server, Level level, int tileX, int tileY) {
        if (server == null || level == null || !WorldGenPools.blockMode() || level.isClient()) return;
        if (!(level instanceof SurfaceLevel) && !(level instanceof CaveLevel) && !(level instanceof DeepCaveLevel)) return;
        int layers = ObjectLayerRegistry.getTotalLayers();
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                if (i == 0 && j == 0) continue;
                int x = tileX + i;
                int y = tileY + j;
                level.regionManager.ensureTileIsLoaded(x, y);
                for (int layer = 0; layer < layers; layer++) {
                    int id = level.objectLayer.getObjectID(layer, x, y);
                    if (id == 0) continue;
                    GameObject o = ObjectRegistry.getObject(id);
                    if (WorldGenPools.isProtectedObject(o) || o.isMultiTile() || level.objectLayer.isPlayerPlaced(layer, x, y)
                            || o.preventsLadderPlacement(level, x, y) != null || (layer == 0 && holdsItems(level, x, y))) continue;
                    level.objectLayer.setObject(layer, x, y, 0);
                    server.network.sendToClientsWithTile(new necesse.engine.network.packet.PacketChangeObject(level, layer, x, y, 0), level, x, y);
                }
                if (level.getTile(x, y).isLiquid) level.sendTileChangePacket(server, x, y, TileRegistry.dirtID);
            }
        }
    }

    /** Called on exit of the generateRegion of the surface, cave and deep cave levels (not when it threw). */
    public static void process(Level level, Region region) {
        if (level == null || region == null || !WorldGenPools.blockMode() || level.isClient()) return;
        if (!(level instanceof SurfaceLevel) && !(level instanceof CaveLevel) && !(level instanceof DeepCaveLevel)) return;
        try {
            apply(level, region, regionCentres(level, region), null, null);
            processed.incrementAndGet();
        } catch (Throwable t) {
            failed("a regiao " + region.regionX + "x" + region.regionY + " de " + level.getIdentifier(), t);
        }
    }

    /**
     * Stage 2: called on exit of DungeonLevel.generateLevel() and TempleLevel.generateNew(...) (not when they threw),
     * so only for a Dungeon or Temple generated now, never for one loaded from a save. The boss arenas are left alone.
     * The safe ring centres and the Temple shrine are found on the whole level before anything is written, so a ring
     * is never cut at a region border; then every region goes through the same pass as in stage 1. No world spawn here.
     */
    public static void processLevel(Level level) {
        if (level == null || !WorldGenPools.dungeonsActive() || level.isClient()) return;
        // the arenas are subclasses, so the exact class match below already leaves them out; kept explicit anyway.
        // Subclasses from other mods are left alone too (a non-goal)
        if (level instanceof DungeonArenaLevel || level instanceof TempleArenaLevel) return;
        if (level.getClass() != DungeonLevel.class && level.getClass() != TempleLevel.class) return;
        long start = System.nanoTime();
        try {
            List<Region> regions = loadedRegions(level);
            boolean[] keep = level instanceof TempleLevel ? shrineMask(level, regions) : null;
            int restored = processWhole(level, regions, new ArrayList<Point>(), keep, true);
            processedLevels.incrementAndGet();
            SRS.log("mundo: nivel " + level.getIdentifier() + " processado em " + (System.nanoTime() - start) / 1000000L + " ms, "
                    + restored + " blocos do caminho restaurados");
        } catch (Throwable t) {
            failed("o nivel " + level.getIdentifier(), t);
        }
    }

    /**
     * Stage 3: called on exit of BiomeMissionIncursionData.getNewIncursionLevel (not when it threw). Every mission
     * reaches it through super before it makes the level a server level and adds its event, so the event counts the
     * drawn level. The perks' presets and ore veins are generated by the level's constructor, before this; what runs
     * after (the perks' and unique modifiers' onIncursionLevelGenerated) stays as the game puts it. Only the 10
     * incursion levels, by exact class: never the Moon and Sun arenas, nor subclasses from other mods. Like stage 2, on
     * the whole level, plus the return portal as a ring centre. Kept in every mode: what the missions count, every ore
     * and every tile-protected block ({@link #incursionMask}); outside the total chaos also the arena circles around the
     * return portal and the boss spawn (the Scrapyard's boss arena is a preset far from the portal). No path repair:
     * incursions are open caves.
     */
    public static void processIncursion(IncursionLevel level, AltarData altarData) {
        if (level == null || !WorldGenPools.incursionsActive() || level.isClient()) return;
        if (!INCURSION_LEVELS.contains(level.getClass())) return;
        long start = System.nanoTime();
        try {
            Point portal = level.getReturnPortalPosition();
            if (portal == null) {
                SRS.warn("mundo: incursao " + level.getIdentifier() + " sem portal de volta, deixada como o jogo gerou");
                return;
            }
            List<Region> regions = loadedRegions(level);
            Point portalTile = new Point(Math.floorDiv(portal.x, 32), Math.floorDiv(portal.y, 32));
            List<Point> centres = new ArrayList<>();
            centres.add(portalTile);
            // the boss spawns at the portal, except in the Scrapyard, whose arena is a preset far from it
            List<Point> circles = new ArrayList<>();
            circles.add(portalTile);
            Point boss = level.getBossSpawnPosition();
            if (boss != null) circles.add(new Point(Math.floorDiv(boss.x, 32), Math.floorDiv(boss.y, 32)));
            int radius = -1;
            if (!"total".equals(mode())) {
                radius = altarData != null && altarData.hasPerk(IncursionPerksRegistry.BIGGER_ARENA) ? INCURSION_ARENA_RADIUS_BIG : INCURSION_ARENA_RADIUS;
            }
            processWhole(level, regions, centres, incursionMask(level, regions, circles, radius), false);
            processedIncursions.incrementAndGet();
            SRS.log("mundo: nivel " + level.getIdentifier() + " processado em " + (System.nanoTime() - start) / 1000000L + " ms ("
                    + level.getClass().getSimpleName() + ", arena de raio " + radius + ")");
        } catch (Throwable t) {
            failed("a incursao " + level.getIdentifier(), t);
        }
    }

    /** Every region of a fixed-size level: the generation set every tile, so every region is loaded (loading one here would generate it). */
    private static List<Region> loadedRegions(Level level) {
        List<Region> regions = new ArrayList<>();
        for (int rx = 0; rx < level.regionManager.getRegionsWidth(); rx++) {
            for (int ry = 0; ry < level.regionManager.getRegionsHeight(); ry++) {
                Region region = level.regionManager.getRegion(rx, ry, false);
                if (region != null) regions.add(region);
            }
        }
        return regions;
    }

    /**
     * The whole-level pass of stages 2 and 3. {@code centres}: safe ring centres besides every layer 0 entrance and every
     * mob of the level, which are added here (a ring is never cut at a region border). {@code keep}: blocks
     * ({@code x * level.tileHeight + y}) left exactly as generated in every mode, or null. {@code repair}: outside the
     * total chaos, put back a walkable path from each exit to the arena entrance ({@link #repairPaths}). Then every
     * region goes through the same pass as in stage 1, and the shores and object validity are checked on the whole
     * level. Returns how many blocks the repair put back.
     */
    private static int processWhole(Level level, List<Region> regions, List<Point> centres, boolean[] keep, boolean repair) {
        boolean record = debug;
        for (Region region : regions) {
            for (int x = 0; x < region.tileWidth; x++) {
                for (int y = 0; y < region.tileHeight; y++) {
                    if (WorldGenPools.isEntrance(ObjectRegistry.getObject(region.objectLayer.getObjectIDByRegion(0, x, y)))) {
                        centres.add(new Point(region.tileXOffset + x, region.tileYOffset + y));
                    }
                }
            }
        }
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs) {
                if (!m.removed()) centres.add(new Point(m.getTileX(), m.getTileY()));
            }
        }
        boolean total = "total".equals(mode());
        // the level as generated, for the path repair (written nowhere yet)
        Snapshot original = repair && !total ? capture(level) : null;
        boolean[] preserved = new boolean[level.tileWidth * level.tileHeight];
        for (Region region : regions) apply(level, region, centres, keep, preserved);
        // the per-region pass computed each region's shores against its neighbours' old tiles
        level.liquidManager.calculateShores();
        dropInvalid(level, preserved, record);
        return original == null ? 0 : repairPaths(level, original);
    }

    /** The Temple shrine (TempleShrinePreset, 5x6) around each epic painting, on any layer; null when there is none. */
    private static boolean[] shrineMask(Level level, List<Region> regions) {
        Set<Integer> epic = new HashSet<>();
        for (String id : PaintingSelectionTable.epicPaintings.keySet()) {
            int objectID = ObjectRegistry.getObjectID(id);
            if (objectID > 0) epic.add(objectID);
        }
        int layers = ObjectLayerRegistry.getTotalLayers();
        int w = level.tileWidth;
        int h = level.tileHeight;
        boolean[] keep = null;
        for (Region region : regions) {
            for (int x = 0; x < region.tileWidth; x++) {
                for (int y = 0; y < region.tileHeight; y++) {
                    for (int layer = 0; layer < layers && !epic.isEmpty(); layer++) {
                        if (!epic.contains(region.objectLayer.getObjectIDByRegion(layer, x, y))) continue;
                        if (keep == null) keep = new boolean[w * h];
                        int sx = region.tileXOffset + x - SHRINE_LEFT;
                        int sy = region.tileYOffset + y - SHRINE_TOP;
                        for (int kx = Math.max(0, sx); kx < Math.min(w, sx + SHRINE_WIDTH); kx++) {
                            for (int ky = Math.max(0, sy); ky < Math.min(h, sy + SHRINE_HEIGHT); ky++) keep[kx * h + ky] = true;
                        }
                    }
                }
            }
        }
        return keep;
    }

    /**
     * What an incursion keeps as generated, in every mode: every block holding on any layer an object a mission counts
     * or a resource ({@link #keptInIncursions}), and every tile-protected block (the Scrapyard's boss arena, the
     * Settlement Ruins' border: players can't break anything there). When {@code radius >= 0} (outside the total chaos),
     * also the circle of that radius around each of {@code circles} (the return portal and the boss spawn).
     */
    private static boolean[] incursionMask(Level level, List<Region> regions, List<Point> circles, int radius) {
        int w = level.tileWidth;
        int h = level.tileHeight;
        int layers = ObjectLayerRegistry.getTotalLayers();
        boolean[] keep = new boolean[w * h];
        for (Region region : regions) {
            for (int x = 0; x < region.tileWidth; x++) {
                for (int y = 0; y < region.tileHeight; y++) {
                    int i = (region.tileXOffset + x) * h + region.tileYOffset + y;
                    if (region.tilesProtectedLayer.isTileProtectedByRegion(x, y)) keep[i] = true;
                    for (int layer = 0; layer < layers && !keep[i]; layer++) {
                        if (keptInIncursions(region.objectLayer.getObjectByRegion(layer, x, y))) keep[i] = true;
                    }
                }
            }
        }
        if (radius < 0) return keep;
        for (Point c : circles) {
            for (int x = Math.max(0, c.x - radius); x <= Math.min(w - 1, c.x + radius); x++) {
                for (int y = Math.max(0, c.y - radius); y <= Math.min(h - 1, c.y + radius); y++) {
                    int dx = x - c.x;
                    int dy = y - c.y;
                    if (dx * dx + dy * dy <= radius * radius) keep[x * h + y] = true;
                }
            }
        }
        return keep;
    }

    /**
     * An object an incursion keeps in every mode: what the missions count (extraction objects, which
     * ExtractionIncursionEvent counts by {@code isIncursionExtractionObject}, and the Settlement Ruins' pylons, which
     * AscendedIncursionEvent counts by the {@code ascendedpylon} ID, an AscendedPylonObject) and every ore
     * ({@code GameObject.isOre}: RockOreObject and SingleOreRockSmall, so every shard, essence, tungsten and crypt ore
     * rock, including the perks' veins, which the level's constructor generates before the hook, plus the fuel skull
     * encasing and pearlescent shard).
     */
    private static boolean keptInIncursions(GameObject o) {
        return o.isIncursionExtractionObject || o.isOre || o instanceof AscendedPylonObject;
    }

    /** The tile and every layer's object and rotation of each block of a fixed-size level. */
    public static final class Snapshot {
        final int width, height, layers;
        final int[] tiles, objects, rotations;

        Snapshot(int width, int height, int layers) {
            this.width = width;
            this.height = height;
            this.layers = layers;
            tiles = new int[width * height];
            objects = new int[width * height * layers];
            rotations = new int[width * height * layers];
        }

        int object(int index, int layer) {
            return objects[index * layers + layer];
        }
    }

    /** Takes a {@link Snapshot} of the whole level (its regions must be loaded). */
    public static Snapshot capture(Level level) {
        int layers = ObjectLayerRegistry.getTotalLayers();
        Snapshot s = new Snapshot(level.tileWidth, level.tileHeight, layers);
        for (int x = 0; x < s.width; x++) {
            for (int y = 0; y < s.height; y++) {
                int i = x * s.height + y;
                s.tiles[i] = level.getTileID(x, y);
                for (int layer = 0; layer < layers; layer++) {
                    s.objects[i * layers + layer] = level.objectLayer.getObjectID(layer, x, y);
                    s.rotations[i * layers + layer] = level.objectLayer.getObjectRotation(layer, x, y);
                }
            }
        }
        return s;
    }

    /** A player walks through it: no object, an object without collision (pressure plate, glyph trap...) or a door. */
    public static boolean walkable(GameObject o) {
        return o == null || o.getID() == 0 || !o.isSolid || o instanceof DoorObject;
    }

    /**
     * Turns into air every base layer object that can't stand where it is, then checks again the neighbours of each one
     * removed (a window or a tree may have lost its support), until nothing changes. Preserved blocks are never touched.
     * The per-region pass already checked its drawn objects, but against the old blocks of the regions processed after
     * it, and an object left alone may have lost its support to a swap.
     */
    private static void dropInvalid(Level level, boolean[] preserved, boolean record) {
        int w = level.tileWidth;
        int h = level.tileHeight;
        boolean[] queued = new boolean[w * h];
        java.util.ArrayDeque<Integer> work = new java.util.ArrayDeque<>();
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                int i = x * h + y;
                if (!preserved[i] && level.objectLayer.getObjectID(0, x, y) != 0) {
                    queued[i] = true;
                    work.add(i);
                }
            }
        }
        while (!work.isEmpty()) {
            int i = work.poll();
            queued[i] = false;
            int x = i / h;
            int y = i % h;
            Region region = level.regionManager.getRegionByTile(x, y, false);
            if (region == null) continue;
            GameObject o = region.objectLayer.getObjectByRegion(0, x - region.tileXOffset, y - region.tileYOffset);
            if (o.getID() == 0 || o.isValid(level, 0, x, y)) continue;
            region.objectLayer.setObjectByRegion(0, x - region.tileXOffset, y - region.tileYOffset, 0);
            if (record) lastInvalidated.add(new Point(x, y));
            for (int[] d : DIRS) {
                int nx = x + d[0];
                int ny = y + d[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int n = nx * h + ny;
                if (preserved[n] || queued[n] || level.objectLayer.getObjectID(0, nx, ny) == 0) continue;
                queued[n] = true;
                work.add(n);
            }
        }
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final Set<String> EXITS = new HashSet<>(Arrays.asList("dungeonexit", "templeexit"));

    /**
     * Stage 2, outside the total chaos: every exit must still reach the arena entrance walking (the walkable objects the
     * generation put on the way, pressure plates, glyph traps and doors, may have been drawn into solid ones). When an
     * exit doesn't, the shortest walkable path of the level as generated ({@code original}) is put back: each block of it
     * whose object no longer lets a player through gets its original tile and the original objects of every layer.
     * Returns how many blocks were put back. Deterministic: fixed scan and neighbour order.
     */
    public static int repairPaths(Level level, Snapshot original) {
        if (original == null || original.width != level.tileWidth || original.height != level.tileHeight) return 0;
        final int w = level.tileWidth;
        final int h = level.tileHeight;
        List<Integer> exits = new ArrayList<>();
        boolean[] target = new boolean[w * h];
        boolean anyTarget = false;
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                GameObject o = ObjectRegistry.getObject(original.object(x * h + y, 0));
                if (!WorldGenPools.isEntrance(o)) continue;
                if (EXITS.contains(o.getStringID())) {
                    exits.add(x * h + y);
                } else {
                    target[x * h + y] = true;
                    anyTarget = true;
                }
            }
        }
        if (!anyTarget) return 0;
        final Snapshot orig = original;
        int restored = 0;
        for (int exit : exits) {
            if (path(w, h, exit, target, i -> walkable(level.getObject(0, i / h, i % h))) != null) continue;
            List<Integer> way = path(w, h, exit, target, i -> walkable(ObjectRegistry.getObject(orig.object(i, 0))));
            if (way == null) continue;
            for (int i : way) {
                if (walkable(level.getObject(0, i / h, i % h))) continue;
                restore(level, original, i);
                restored++;
            }
        }
        return restored;
    }

    /** Puts back the block's tile and the objects and rotations of every layer as in the snapshot. */
    private static void restore(Level level, Snapshot s, int i) {
        int x = i / s.height;
        int y = i % s.height;
        Region region = level.regionManager.getRegionByTile(x, y, false);
        if (region == null) return;
        int rx = x - region.tileXOffset;
        int ry = y - region.tileYOffset;
        if (region.tileLayer.getTileIDByRegion(rx, ry) != s.tiles[i]) region.tileLayer.setTileByRegion(rx, ry, s.tiles[i]);
        for (int layer = 0; layer < s.layers; layer++) {
            region.objectLayer.setObjectByRegion(layer, rx, ry, s.objects[i * s.layers + layer]);
            region.objectLayer.setObjectRotationByRegion(layer, rx, ry, s.rotations[i * s.layers + layer]);
        }
        if (debug) lastRepaired.add(new Point(x, y));
    }

    /**
     * BFS over 4-neighbour blocks that pass (index {@code x * h + y}), from {@code start}, in a fixed order. Returns the
     * blocks from the first one after the start to the one touching a target (empty when the start touches one), or null
     * when no target is reached.
     */
    private static List<Integer> path(int w, int h, int start, boolean[] target, java.util.function.IntPredicate passes) {
        int[] parent = new int[w * h];
        Arrays.fill(parent, -2);
        parent[start] = -1;
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int i = queue.poll();
            int x = i / h;
            int y = i % h;
            for (int[] d : DIRS) {
                int nx = x + d[0];
                int ny = y + d[1];
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int n = nx * h + ny;
                if (target[n]) {
                    List<Integer> way = new ArrayList<>();
                    for (int p = i; p != start; p = parent[p]) way.add(p);
                    Collections.reverse(way);
                    return way;
                }
                if (parent[n] != -2) continue;
                parent[n] = i;
                if (passes.test(n)) queue.add(n);
            }
        }
        return null;
    }

    /** Every error is counted; only the first few are logged in full, so a bug can't flood the log. */
    private static void failed(String what, Throwable t) {
        int n = errors.incrementAndGet();
        if (n <= LOGGED_ERRORS) {
            SRS.warn("mundo: falha ao processar " + what + ": " + t);
            t.printStackTrace();
        } else if (n == LOGGED_ERRORS + 1) {
            SRS.warn("mundo: mais falhas ao processar regioes ou niveis; as proximas so sao contadas, sem log");
        }
    }

    /**
     * Stage 1 safe point centres of a region besides its own ladders and entrances (which {@link #apply} finds): the
     * world spawn, a ladder or entrance on the edge of a neighbour region generated before (its ring reaches into this
     * one) and every mob the generation placed in the region.
     */
    private static List<Point> regionCentres(Level level, Region region) {
        int w = region.tileWidth;
        int h = region.tileHeight;
        int ox = region.tileXOffset;
        int oy = region.tileYOffset;
        List<Point> centres = new ArrayList<>();
        WorldEntity world = level.getWorldEntity();
        if (world != null && world.spawnTile != null && level.getIdentifier().equals(world.spawnLevelIdentifier)) {
            centres.add(new Point(world.spawnTile.x, world.spawnTile.y));
        }
        // only loaded neighbours are read; loading one here would generate it
        for (int x = ox - 1; x <= ox + w; x++) {
            for (int y = oy - 1; y <= oy + h; y++) {
                if (x >= ox && x < ox + w && y >= oy && y < oy + h) continue;
                Region n = level.regionManager.getRegionByTile(x, y, false);
                if (n == null || n == region) continue;
                if (WorldGenPools.isEntrance(ObjectRegistry.getObject(n.objectLayer.getObjectIDByRegion(0, x - n.tileXOffset, y - n.tileYOffset)))) {
                    centres.add(new Point(x, y));
                }
            }
        }
        synchronized (level.entityManager.lock) {
            for (Mob m : level.entityManager.mobs.getInRegion(region.regionX, region.regionY)) centres.add(new Point(m.getTileX(), m.getTileY()));
        }
        return centres;
    }

    /**
     * The per-region pass both stages share. {@code centres}: safe ring centres besides the ladders and entrances in
     * the region (a centre may lie outside it: only the ring blocks inside are marked). {@code keep}: when not null (a
     * fixed-size level), its {@code x * level.tileHeight + y} entries mark the blocks left exactly as generated (tile
     * and every layer), in every mode. {@code preservedOut}: when not null (a fixed-size level), its entries are set
     * for the preserved blocks of the region.
     */
    private static void apply(Level level, Region region, List<Point> centres, boolean[] keep, boolean[] preservedOut) {
        String mode = mode();
        boolean total = "total".equals(mode);
        long key = levelKey(level);
        int w = region.tileWidth;
        int h = region.tileHeight;
        int ox = region.tileXOffset;
        int oy = region.tileYOffset;
        int layers = ObjectLayerRegistry.getTotalLayers();
        Rectangle bounds = new Rectangle(ox, oy, w, h);

        int[] tiles = new int[w * h];
        int[] objects = new int[w * h];
        // preserved: left exactly as generated; safe: walkable, original tile (never liquid), no object
        boolean[] preserved = new boolean[w * h];
        boolean[] safe = new boolean[w * h];
        boolean record = debug;
        int[][] debugOriginals = record ? new int[w * h][] : null;

        // 1. originals and preserved blocks
        for (int rx = 0; rx < w; rx++) {
            for (int ry = 0; ry < h; ry++) {
                int i = rx * h + ry;
                int x = ox + rx;
                int y = oy + ry;
                tiles[i] = region.tileLayer.getTileIDByRegion(rx, ry);
                objects[i] = region.objectLayer.getObjectIDByRegion(0, rx, ry);
                GameObject base = ObjectRegistry.getObject(objects[i]);
                if (WorldGenPools.isProtectedObject(base)) {
                    preserved[i] = true;
                    // only ladders, entrances and exits get a walkable ring; altars, pedestals, flags... are only kept
                    if (WorldGenPools.isEntrance(base)) markSafe(safe, ox, oy, w, h, x, y);
                }
                if (record) {
                    int[] orig = new int[1 + layers];
                    orig[0] = tiles[i];
                    for (int layer = 0; layer < layers; layer++) orig[1 + layer] = region.objectLayer.getObjectIDByRegion(layer, rx, ry);
                    debugOriginals[i] = orig;
                }
                if (!total && (keepsObject(base) || (objects[i] != 0 && holdsItems(level, x, y)))) preserved[i] = true;
                for (int layer = 0; layer < layers && !preserved[i]; layer++) {
                    int id = region.objectLayer.getObjectIDByRegion(layer, rx, ry);
                    if (id == 0) continue;
                    GameObject o = ObjectRegistry.getObject(id);
                    if (!o.isMultiTile()) continue;
                    // total chaos clears whole multi-tile objects, except the ones reaching into another region
                    if (!total || !bounds.contains(o.getMultiTile(region.objectLayer.getObjectRotationByRegion(layer, rx, ry)).getTileRectangle(x, y))) {
                        preserved[i] = true;
                    }
                }
                if (keep != null && keep[x * level.tileHeight + y]) preserved[i] = true;
            }
        }

        // 2. safe points: protected entrances (above) and the given centres (stage 1: the world spawn, entrances on a
        // loaded neighbour's edge and the region's mobs; stage 2: every entrance and mob of the level)
        for (Point c : centres) markSafe(safe, ox, oy, w, h, c.x, c.y);

        // 3. tiles first, so the objects are checked against their final ground
        for (int rx = 0; rx < w; rx++) {
            for (int ry = 0; ry < h; ry++) {
                int i = rx * h + ry;
                if (preserved[i]) continue;
                int tile;
                if (safe[i]) {
                    tile = TileRegistry.getTile(tiles[i]).isLiquid ? TileRegistry.dirtID : tiles[i];
                } else {
                    tile = decideTile(key, ox + rx, oy + ry, TileRegistry.getTile(tiles[i]), ObjectRegistry.getObject(objects[i]));
                }
                if (tile != tiles[i]) region.tileLayer.setTileByRegion(rx, ry, tile);
            }
        }
        // the game's own tile rules (water touching lava turns into rock) and the shores, which the objects'
        // validity reads and the game only computes after generation
        for (int rx = 0; rx < w; rx++) {
            for (int ry = 0; ry < h; ry++) {
                region.tileLayer.getTileByRegion(rx, ry).tickValid(level, ox + rx, oy + ry, true);
            }
        }
        region.liquidData.updateShoresFull();

        // 4. objects
        boolean[] placed = new boolean[w * h];
        for (int rx = 0; rx < w; rx++) {
            for (int ry = 0; ry < h; ry++) {
                int i = rx * h + ry;
                if (preserved[i]) continue;
                if (total || safe[i]) {
                    for (int layer = 0; layer < layers; layer++) {
                        if (region.objectLayer.getObjectIDByRegion(layer, rx, ry) != 0) region.objectLayer.setObjectByRegion(layer, rx, ry, 0);
                    }
                }
                if (safe[i]) continue;
                int x = ox + rx;
                int y = oy + ry;
                int object = decideObject(key, x, y, ObjectRegistry.getObject(objects[i]));
                if (object == 0 || (!total && object == objects[i])) continue;
                region.objectLayer.setObjectByRegion(0, rx, ry, object);
                region.objectLayer.setObjectRotationByRegion(0, rx, ry, index(tileHash(key, x, y, SALT_ROTATION), 4));
                placed[i] = true;
            }
        }

        // 5. a drawn object that can't stand on its tile (a torch on water) becomes air instead of breaking later
        for (int rx = 0; rx < w; rx++) {
            for (int ry = 0; ry < h; ry++) {
                int i = rx * h + ry;
                if (!placed[i]) continue;
                GameObject o = region.objectLayer.getObjectByRegion(0, rx, ry);
                if (!o.isValid(level, 0, ox + rx, oy + ry)) {
                    region.objectLayer.setObjectByRegion(0, rx, ry, 0);
                    placed[i] = false;
                    if (record) lastInvalidated.add(new Point(ox + rx, oy + ry));
                }
            }
        }

        // 6. drawn chests: half of them get the loot of one of the game's chest tables
        List<LootTable> loot = WorldGenPools.chestLoot();
        for (int rx = 0; rx < w && !loot.isEmpty(); rx++) {
            for (int ry = 0; ry < h; ry++) {
                int i = rx * h + ry;
                if (!placed[i]) continue;
                int x = ox + rx;
                int y = oy + ry;
                if (!WorldGenPools.isChest(region.objectLayer.getObjectByRegion(0, rx, ry))) continue;
                long lootHash = tileHash(key, x, y, SALT_LOOT);
                if (chance(lootHash) >= 0.5) continue;
                ObjectEntity oe = level.entityManager.getObjectEntity(x, y);
                if (oe == null || !oe.implementsOEInventory()) continue;
                loot.get(index(tileHash(key, x, y, SALT_LOOT_TABLE), loot.size())).applyToLevel(new GameRandom(lootHash), 1F, level, x, y);
            }
        }

        if (preservedOut != null) {
            for (int rx = 0; rx < w; rx++) {
                for (int ry = 0; ry < h; ry++) {
                    if (preserved[rx * h + ry]) preservedOut[(ox + rx) * level.tileHeight + oy + ry] = true;
                }
            }
        }

        if (record) {
            for (int rx = 0; rx < w; rx++) {
                for (int ry = 0; ry < h; ry++) {
                    int i = rx * h + ry;
                    Point p = new Point(ox + rx, oy + ry);
                    lastOriginals.put(p, debugOriginals[i]);
                    if (preserved[i] || safe[i]) lastKept.add(p);
                    if (preserved[i]) lastPreserved.add(p);
                }
            }
        }
    }

    private static void markSafe(boolean[] safe, int ox, int oy, int w, int h, int cx, int cy) {
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy - 1; y <= cy + 1; y++) {
                int rx = x - ox;
                int ry = y - oy;
                if (rx >= 0 && ry >= 0 && rx < w && ry < h) safe[rx * h + ry] = true;
            }
        }
    }

    /**
     * The block's object entity holds items: a chest, sack, backpack, cooling box... the generation filled. Kept with
     * its items outside the total chaos, and never cleared around a ladder.
     */
    private static boolean holdsItems(Level level, int x, int y) {
        ObjectEntity oe = level.entityManager.getObjectEntity(x, y);
        if (oe == null || !oe.implementsOEInventory()) return false;
        Inventory inventory = ((OEInventory) oe).getInventory();
        if (inventory == null) return false;
        for (int s = 0; s < inventory.getSize(); s++) {
            if (!inventory.isSlotClear(s)) return true;
        }
        return false;
    }

}
