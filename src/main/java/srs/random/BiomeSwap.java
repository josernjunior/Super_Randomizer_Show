package srs.random;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import necesse.engine.registries.BiomeRegistry;
import necesse.level.maps.CaveLevel;
import necesse.level.maps.DeepCaveLevel;
import necesse.level.maps.Level;
import necesse.level.maps.SurfaceLevel;
import necesse.level.maps.regionSystem.Region;
import srs.core.SRS;
import srs.core.SeedRandom;

/**
 * Pure decision of the biome swap modes of world generation (19): which surface biome's terrain each surface
 * biome is generated as, and (in allbiomes) which biome's mobs, music and weather each one gets.
 * Decisions use string IDs only; the numeric arrays are lookups built from them in postInit.
 */
public final class BiomeSwap {

    public static final List<String> SURFACE = Collections.unmodifiableList(Arrays.asList(
            "desert", "forest", "plains", "snow", "swamp"));

    public static final List<String> ALL_CANDIDATES;

    /**
     * Identities that are never drawn, found by the self test (wgb-identities) on 1.4.1:
     * ascendedvoid: getMobSpawnTable and getCritterSpawnTable return null (ServerClient.getMobSpawnTable includes the
     * table, so spawning there throws), its spawn rate is 0 and its music list is empty.
     */
    public static final Set<String> EXCLUDED_IDENTITIES = Collections.unmodifiableSet(new TreeSet<String>(Arrays.asList(
            "ascendedvoid")));

    static {
        List<String> l = new ArrayList<>(SURFACE);
        l.addAll(Arrays.asList("dungeon", "piratevillage", "temple", "forestdeepcave", "snowdeepcave", "swampdeepcave",
                "desertdeepcave", "slimecave", "graveyard", "spidercastle", "crystalhollow", "scrapyard",
                "settlementruins", "ascendedvoid"));
        Collections.sort(l);
        ALL_CANDIDATES = Collections.unmodifiableList(l);
    }

    private static int[] terrainById = new int[0];
    private static int[] identityById = new int[0];
    private static int[] originByTerrainId = new int[0];

    private BiomeSwap() {
    }

    private static Random rng(long seed, String key) {
        return new Random(SeedRandom.mix(seed, key));
    }

    /** Derangement of the 5 surface biomes: a bijection with no fixed point. */
    public static Map<String, String> terrainMap(long seed) {
        List<String> sorted = new ArrayList<>(SURFACE);
        Collections.sort(sorted);
        List<String> shuffled = new ArrayList<>(sorted);
        Random r = rng(seed, "worldgen-biomes");
        while (true) {
            Collections.shuffle(shuffled, r);
            boolean fixed = false;
            for (int i = 0; i < sorted.size(); i++) {
                if (sorted.get(i).equals(shuffled.get(i))) {
                    fixed = true;
                    break;
                }
            }
            if (!fixed) break;
        }
        Map<String, String> out = new TreeMap<>();
        for (int i = 0; i < sorted.size(); i++) out.put(sorted.get(i), shuffled.get(i));
        return out;
    }

    /**
     * Identities allbiomes must always hand out: boss spawn items check the recorded biome where they are used
     * (Ancient Vulture: desert; Swamp Guardian: swamp; Queen Spider: cave + snow; Cryo Queen: deep cave + snow;
     * Pest Warden: deep cave + swamp), so a world without one of these identities could never summon that boss.
     */
    public static final List<String> REQUIRED_IDENTITIES = Collections.unmodifiableList(Arrays.asList("desert", "snow", "swamp"));

    /**
     * biomes: same as the terrain. allbiomes: one draw per surface origin; forest (the spawn biome) only among the
     * surface 5. The whole map is drawn again (attempt n > 0 adds "#n" to every key) until desert, snow and swamp are
     * each the identity of at least one origin (about 1 attempt in 47 passes).
     */
    public static Map<String, String> identityMap(long seed, String mode) {
        if (!WorldGenPools.ALL_BIOMES.equals(mode)) return terrainMap(seed);
        for (int attempt = 0; ; attempt++) {
            Map<String, String> out = drawIdentities(seed, attempt);
            if (out.values().containsAll(REQUIRED_IDENTITIES)) return out;
        }
    }

    /** Draws identityMap needed for this seed in allbiomes (self test). */
    public static int identityAttempts(long seed) {
        for (int attempt = 0; ; attempt++) {
            if (drawIdentities(seed, attempt).values().containsAll(REQUIRED_IDENTITIES)) return attempt + 1;
        }
    }

    private static Map<String, String> drawIdentities(long seed, int attempt) {
        String suffix = attempt == 0 ? "" : "#" + attempt;
        Map<String, String> out = new TreeMap<>();
        for (String origin : SURFACE) {
            List<String> pool = new ArrayList<>("forest".equals(origin) ? SURFACE : ALL_CANDIDATES);
            pool.removeAll(EXCLUDED_IDENTITIES);
            Collections.sort(pool);
            out.put(origin, pool.get(rng(seed, "worldgen-biome-identity:" + origin + suffix).nextInt(pool.size())));
        }
        return out;
    }

    public static void build() {
        if (!WorldGenPools.biomeMode()) return;
        long seed = SRS.seed();
        int n = BiomeRegistry.getTotalBiomes();
        terrainById = new int[n];
        identityById = new int[n];
        originByTerrainId = new int[n];
        Arrays.fill(terrainById, -1);
        Arrays.fill(identityById, -1);
        Arrays.fill(originByTerrainId, -1);
        Map<String, String> terrain = terrainMap(seed);
        Map<String, String> identity = identityMap(seed, SRS.settings().worldGenMode.toLowerCase());
        for (String origin : SURFACE) {
            int o = id(origin);
            int t = id(terrain.get(origin));
            int i = id(identity.get(origin));
            if (o < 0 || t < 0 || i < 0) {
                SRS.warn("mundo: bioma desconhecido na troca de biomas: " + origin + " -> " + terrain.get(origin) + " / " + identity.get(origin));
                continue;
            }
            terrainById[o] = t;
            identityById[o] = i;
            originByTerrainId[t] = o;
        }
    }

    /** Spoiler lines for section 19, only in biome modes. */
    static List<String> spoilerLines() {
        List<String> out = new ArrayList<>();
        if (!WorldGenPools.biomeMode()) return out;
        long seed = SRS.seed();
        out.add("Terreno (bioma original -> gerado como): " + pairs(terrainMap(seed)));
        if (WorldGenPools.ALL_BIOMES.equalsIgnoreCase(SRS.settings().worldGenMode)) {
            out.add("Identidade (bioma original -> mobs, musica e clima de): " + pairs(identityMap(seed, WorldGenPools.ALL_BIOMES)));
            out.add("Fora da identidade: " + String.join(", ", new TreeSet<>(EXCLUDED_IDENTITIES)));
        }
        return out;
    }

    private static int id(String s) {
        try {
            return BiomeRegistry.getBiomeIDRaw(s);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static String pairs(Map<String, String> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : new TreeMap<>(m).entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getKey()).append(" -> ").append(e.getValue());
        }
        return sb.toString();
    }

    /** Terrain biome ID for a surface biome ID, or -1 when it is not swapped. */
    public static int terrain(int biomeID) {
        return biomeID >= 0 && biomeID < terrainById.length ? terrainById[biomeID] : -1;
    }

    /** Identity of the origin whose terrain is this one; the given value when it is not a swapped terrain. */
    public static int identityForTerrain(int terrainBiomeID) {
        if (terrainBiomeID < 0 || terrainBiomeID >= originByTerrainId.length) return terrainBiomeID;
        int origin = originByTerrainId[terrainBiomeID];
        return origin < 0 ? terrainBiomeID : identityById[origin];
    }

    /**
     * Depth of the SurfaceLevel/CaveLevel/DeepCaveLevel.generateRegion calls running on this thread. Per thread and
     * not per level or generator stack: the stack is created lazily inside the generation, and presets may load a
     * neighbour region (a nested generation) on the same thread.
     */
    private static final ThreadLocal<int[]> DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };

    /** Generations that turned the swap on in this session (for the self test). */
    private static final java.util.concurrent.atomic.AtomicInteger ENTERED = new java.util.concurrent.atomic.AtomicInteger();

    /** Same rule on enter and exit (the settings are frozen), so the exit undoes exactly what the enter did. */
    private static boolean swaps(Level level) {
        if (level == null || terrainById.length == 0 || !WorldGenPools.biomeMode() || level.isClient()) return false;
        Class<?> c = level.getClass();
        return c == SurfaceLevel.class || c == CaveLevel.class || c == DeepCaveLevel.class;
    }

    /** Enter of generateRegion: turns the swap on for this thread. */
    public static void enterGeneration(Level level) {
        if (!swaps(level)) return;
        DEPTH.get()[0]++;
        ENTERED.incrementAndGet();
    }

    /**
     * Regions whose identities presetsStarting already wrote on this thread (their generateRegion is still running).
     * The rewrite is not idempotent (an identity can be another origin's terrain), so exitGeneration skips them.
     */
    private static final ThreadLocal<Set<Region>> REWRITTEN = new ThreadLocal<Set<Region>>() {
        @Override
        protected Set<Region> initialValue() {
            return Collections.newSetFromMap(new java.util.IdentityHashMap<Region, Boolean>());
        }
    };

    /** Self test: called with each region whose presets are about to run during a swapped generation, after the rewrite. */
    public static volatile java.util.function.Consumer<Region> presetProbe;

    /**
     * Enter of WorldEntity.runPresetGenerationInRegion, which SurfaceLevel/CaveLevel/DeepCaveLevel.generateRegion call
     * in their finally, after the main loop and the biomes' terrain generation. In allbiomes the region gets its
     * identities here, before any preset runs: cave chest rooms and ruins pick their room by level.getBiome, so they
     * read the identity whatever order the regions are generated in (the regions a preset run generates, its
     * generation group's or ensureRegionsAreGenerated's, each pass through here in their own generateRegion first).
     */
    public static void presetsStarting(Region region) {
        if (region == null || region.manager == null) return;
        Level level = region.manager.level;
        if (!swaps(level) || DEPTH.get()[0] <= 0) return;
        if (WorldGenPools.ALL_BIOMES.equals(SRS.settings().worldGenMode) && REWRITTEN.get().add(region)) rewriteIdentity(level, region);
        java.util.function.Consumer<Region> probe = presetProbe;
        if (probe != null) probe.accept(region);
    }

    /**
     * Exit of generateRegion, also when it threw: turns the swap off. In allbiomes the identities are normally written
     * before the presets (presetsStarting); a region generated (ok) that did not get them there gets them now.
     */
    public static void exitGeneration(Level level, Region region, boolean ok) {
        if (!swaps(level)) return;
        int[] depth = DEPTH.get();
        if (depth[0] > 0) depth[0]--;
        if (region == null || REWRITTEN.get().remove(region)) return;
        if (!ok || !WorldGenPools.ALL_BIOMES.equals(SRS.settings().worldGenMode)) return;
        rewriteIdentity(level, region);
    }

    /**
     * Radius in tiles, around the world's spawn tile on the surface, where allbiomes keeps the terrain biome (a surface
     * biome) instead of writing the identity. 64 is the range WorldEntity.initServer generates around the spawn when the
     * world is created, and it covers the hostile mob spawn ring (Mob.MOB_SPAWN_AREA: 700 to 1400 pixels, up to about 44
     * tiles) of a player who walks up to 20 tiles from the spawn. SpawnTileFinder only checks forest at 8 points 6
     * regions away (or falls back to a section average), so the spawn tile itself can be in another origin biome.
     */
    public static final int SPAWN_SURFACE_RADIUS = 64;

    private static volatile java.lang.reflect.Field hasFoundSpawnField;
    private static volatile boolean warnedNoSpawn;

    /**
     * The world's spawn tile when blocks of this level around it keep a surface identity, else null: only the surface
     * level, only once the spawn was found. WorldEntity.initServer sets defaultSpawnTile (with hasFoundSpawn) right after
     * SpawnTileFinder, which only reads the generator stack and the preset plans, and before it loads the first surface
     * regions; a loaded world sets both on load. defaultSpawnTile is the found spawn and never changes afterwards (the
     * creative "set world spawn" only moves spawnTile), so the same world always generates the same way.
     */
    public static java.awt.Point spawnAreaCentre(Level level) {
        // the main menu's background SurfaceLevel has no server and a debug world entity that never finds a spawn
        if (level == null || !level.isServer() || level.getClass() != SurfaceLevel.class
                || !necesse.engine.util.LevelIdentifier.SURFACE_IDENTIFIER.equals(level.getIdentifier())) return null;
        necesse.engine.world.WorldEntity world = level.getWorldEntity();
        if (world == null) return null;
        java.awt.Point tile = world.defaultSpawnTile != null ? world.defaultSpawnTile : world.spawnTile;
        if (tile == null) return null;
        if (!hasFoundSpawn(world)) {
            if (!warnedNoSpawn) {
                warnedNoSpawn = true;
                SRS.warn("mundo: regiao da superficie gerada antes de o jogo achar o spawn; a area do spawn nao foi garantida nela");
            }
            return null;
        }
        return tile;
    }

    /** True when the block is within {@link #SPAWN_SURFACE_RADIUS} of the centre (null: never). */
    public static boolean inSpawnArea(java.awt.Point centre, int tileX, int tileY) {
        if (centre == null) return false;
        long dx = tileX - centre.x;
        long dy = tileY - centre.y;
        return dx * dx + dy * dy <= (long) SPAWN_SURFACE_RADIUS * SPAWN_SURFACE_RADIUS;
    }

    private static boolean hasFoundSpawn(necesse.engine.world.WorldEntity world) {
        try {
            java.lang.reflect.Field f = hasFoundSpawnField;
            if (f == null) {
                f = necesse.engine.world.WorldEntity.class.getDeclaredField("hasFoundSpawn");
                f.setAccessible(true);
                hasFoundSpawnField = f;
            }
            return f.getBoolean(world);
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Every block holding a swapped terrain gets the identity of the biome it came from, except, on the surface, the
     * blocks within {@link #SPAWN_SURFACE_RADIUS} of the spawn, which keep their terrain (a surface biome, what the
     * biomes mode records), so a new player never starts among dungeon, temple or incursion mobs.
     */
    private static void rewriteIdentity(Level level, Region region) {
        try {
            java.awt.Point spawn = spawnAreaCentre(level);
            for (int x = 0; x < region.tileWidth; x++) {
                for (int y = 0; y < region.tileHeight; y++) {
                    if (inSpawnArea(spawn, region.tileXOffset + x, region.tileYOffset + y)) continue;
                    int terrain = region.biomeLayer.getBiomeIDByRegion(x, y);
                    int identity = identityForTerrain(terrain);
                    if (identity >= 0 && identity != terrain) region.biomeLayer.setBiomeByRegion(x, y, identity);
                }
            }
        } catch (Throwable t) {
            SRS.warn("mundo: falha ao gravar a identidade dos biomas na regiao " + region.regionX + "x" + region.regionY + " de "
                    + level.getIdentifier() + ": " + t);
        }
    }

    /** Exit of BiomeGeneratorStack.getExpensiveBiomeID/getSpreadBiomeID: the swapped terrain while a generation runs. */
    public static int swapGenerated(int biomeID) {
        if (terrainById.length == 0 || DEPTH.get()[0] <= 0) return biomeID;
        int t = terrain(biomeID);
        return t < 0 ? biomeID : t;
    }

    /** Swap depth on this thread (self test). */
    public static int generating() {
        return DEPTH.get()[0];
    }

    /** Generations that turned the swap on in this session (self test). */
    public static int entered() {
        return ENTERED.get();
    }

}
