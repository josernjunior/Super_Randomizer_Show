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
import necesse.level.maps.biomes.Biome;
import necesse.level.maps.regionSystem.Region;
import srs.core.SRS;
import srs.core.SeedRandom;

/**
 * Pure decision of the biome swap modes of world generation (19): which surface biome's terrain each surface
 * biome is generated as, and (in allbiomes) which biome's weather and cave chest rooms and ruins each one gets (its
 * identity; mobs, music and everything else follow the terrain recorded in the block).
 * Decisions use string IDs only; the numeric arrays are lookups built from them in postInit.
 */
public final class BiomeSwap {

    public static final List<String> SURFACE = Collections.unmodifiableList(Arrays.asList(
            "desert", "forest", "plains", "snow", "swamp"));

    public static final List<String> ALL_CANDIDATES;

    /**
     * Identities that are never drawn: the ones whose weather (canRain, getRainColor, getWindModifier and the wind
     * limits) or cave chest rooms and ruins (getNew{Cave,DeepCave}{ChestRoom,Ruins}Preset) throw or give a null room,
     * found by the self test (wgb-identities). None on 1.4.1: all 19 candidates pass (ascendedvoid, left out before
     * for its null mob tables, now only lends weather and the default cave rooms, which work).
     */
    public static final Set<String> EXCLUDED_IDENTITIES = Collections.unmodifiableSet(new TreeSet<String>());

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
     * True only with allbiomes active: the identity applies to weather and cave chest rooms/ruins. Written once, last,
     * by build() in postInit, before any level exists, and read first on every Level.getBiome call (LevelGetBiomePatch),
     * so it is a plain static field (the self test flips it on its own thread and puts it back).
     */
    public static boolean identityOn;

    /**
     * biomes: same as the terrain. allbiomes: one free draw per surface origin among every candidate but the excluded
     * ones (no restriction on the origin, no required identity). The identity only applies to weather and cave chest
     * rooms and ruins; the terrain is recorded as in biomes.
     */
    public static Map<String, String> identityMap(long seed, String mode) {
        if (!WorldGenPools.ALL_BIOMES.equals(mode)) return terrainMap(seed);
        Map<String, String> out = freeIdentityMap(seed);
        if (!out.containsValue("desert")) {
            // the deep desert chest rooms and ruins (Dragon Souls) must exist: one seeded origin becomes desert
            List<String> origins = new ArrayList<>(SURFACE);
            Collections.sort(origins);
            out.put(origins.get(rng(seed, "worldgen-biome-identity-desert").nextInt(origins.size())), "desert");
        }
        return out;
    }

    /** The free draw alone, before desert is guaranteed. */
    public static Map<String, String> freeIdentityMap(long seed) {
        Map<String, String> out = new TreeMap<>();
        for (String origin : SURFACE) {
            List<String> pool = new ArrayList<>(ALL_CANDIDATES);
            pool.removeAll(EXCLUDED_IDENTITIES);
            Collections.sort(pool);
            out.put(origin, pool.get(rng(seed, "worldgen-biome-identity:" + origin).nextInt(pool.size())));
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
        Biome[] byTerrain = new Biome[n];
        for (int t = 0; t < n; t++) {
            int i = identityForTerrain(t);
            if (i != t && i >= 0) byTerrain[t] = BiomeRegistry.getBiome(i);
        }
        identityByTerrain = byTerrain;
        identityOn = WorldGenPools.ALL_BIOMES.equalsIgnoreCase(SRS.settings().worldGenMode);
    }

    /** Identity biome by terrain biome ID; null where the identity is the terrain itself. */
    private static Biome[] identityByTerrain = new Biome[0];

    /** Spoiler lines for section 19, only in biome modes. */
    static List<String> spoilerLines() {
        List<String> out = new ArrayList<>();
        if (!WorldGenPools.biomeMode()) return out;
        long seed = SRS.seed();
        out.add("Terreno (bioma original -> gerado como): " + pairs(terrainMap(seed)));
        if (WorldGenPools.ALL_BIOMES.equalsIgnoreCase(SRS.settings().worldGenMode)) {
            out.add("Clima e salas de bau (bioma original -> de): " + pairs(identityMap(seed, WorldGenPools.ALL_BIOMES)));
            out.add("Fora da identidade: " + (EXCLUDED_IDENTITIES.isEmpty() ? "nenhum" : String.join(", ", new TreeSet<>(EXCLUDED_IDENTITIES))));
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
     * Per thread state: the depth of the SurfaceLevel/CaveLevel/DeepCaveLevel.generateRegion calls running on this
     * thread, and the identity contexts open on it. Per thread and not per level or generator stack: the stack is
     * created lazily inside the generation, presets may load a neighbour region (a nested generation) on the same
     * thread, and the rain rows are drawn on a pool of threads.
     */
    private static final class State {
        int depth;
        /** Generation depth each open identity context was opened at, innermost last. */
        int[] contexts = new int[4];
        int open;
    }

    private static final ThreadLocal<State> STATE = new ThreadLocal<State>() {
        @Override
        protected State initialValue() {
            return new State();
        }
    };

    /** Identity contexts open on every thread together: 0 lets Level.getBiome skip the thread local. */
    private static final java.util.concurrent.atomic.AtomicInteger OPEN = new java.util.concurrent.atomic.AtomicInteger();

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
        STATE.get().depth++;
        ENTERED.incrementAndGet();
    }

    /** Exit of generateRegion, also when it threw: turns the swap off. */
    public static void exitGeneration(Level level, Region region, boolean ok) {
        if (!swaps(level)) return;
        State s = STATE.get();
        if (s.depth > 0) s.depth--;
    }

    /** Exit of BiomeGeneratorStack.getExpensiveBiomeID/getSpreadBiomeID: the swapped terrain while a generation runs. */
    public static int swapGenerated(int biomeID) {
        if (terrainById.length == 0 || STATE.get().depth <= 0) return biomeID;
        int t = terrain(biomeID);
        return t < 0 ? biomeID : t;
    }

    /**
     * Name of LevelDrawUtils' synthetic lambda that draws one row of rain (RainRowPatch, self test): the one inside
     * addRainDrawProcesses that calls Level.getBiome and Biome.canRain/getRainTexture/getRainColor. javac numbers
     * lambdas per class, so a game update can change it: find it again with
     * {@code javap -p -c -cp Necesse.jar necesse.gfx.drawables.LevelDrawUtils}.
     */
    public static final String RAIN_ROW_LAMBDA = "lambda$addRainDrawProcesses$33";

    private static void open(State s) {
        if (s.open == s.contexts.length) s.contexts = Arrays.copyOf(s.contexts, s.open * 2);
        s.contexts[s.open++] = s.depth;
        OPEN.incrementAndGet();
    }

    /**
     * Opens an identity context on this thread (weather: wind per block, a row of rain; self test), only with
     * allbiomes. It applies at the generation depth it was opened at (0 outside any generation), so a region generated
     * inside it still reads its terrain. Returns whether it opened one: the caller closes it with exitIdentityContext
     * only then, also when it threw.
     */
    public static boolean enterIdentityContext() {
        if (!identityOn) return false;
        open(STATE.get());
        return true;
    }

    /** Closes the innermost identity context of this thread (only after an enter that returned true). */
    public static void exitIdentityContext() {
        State s = STATE.get();
        if (s.open <= 0) return;
        s.open--;
        OPEN.decrementAndGet();
    }


    /** Self test: called with every call presetBiome answers (level, tile and the biome it gave). */
    public static volatile PresetBiomeProbe presetBiomeProbe;

    /** Self test probe of presetBiome. */
    public interface PresetBiomeProbe {
        void seen(Level level, int tileX, int tileY, Biome given);
    }

    /**
     * Stands in for the one level.getBiome(centre) call of the place functions of ChestRoomWorldPreset and
     * CaveRuinsWorldPreset (PresetPlaceBiomePatch rewrites that call site, and only that one), which pick the cave
     * chest room or ruin of a new cave or deep cave region: in allbiomes, on the server, on exactly CaveLevel or
     * DeepCaveLevel, the identity of the recorded terrain; everywhere else the terrain. The rest of those place
     * functions (ensureRegionsAreGenerated before, applyToLevel after) and every other preset (shore tiles under
     * liquid, PresetUtils.addShoreTiles, for one) keep reading the terrain through Level.getBiome.
     */
    public static Biome presetBiome(Level level, int tileX, int tileY) {
        Biome terrain = level.getBiome(tileX, tileY);
        Biome out = terrain;
        Class<?> c = level.getClass();
        if (identityOn && terrain != null && !level.isClient() && (c == CaveLevel.class || c == DeepCaveLevel.class)) {
            Biome[] byTerrain = identityByTerrain;
            int t = terrain.getID();
            Biome identity = t >= 0 && t < byTerrain.length ? byTerrain[t] : null;
            if (identity != null) out = identity;
        }
        PresetBiomeProbe probe = presetBiomeProbe;
        if (probe != null) {
            try {
                probe.seen(level, tileX, tileY, out);
            } catch (Throwable t) {
                SRS.warn("mundo: sonda das salas de bau falhou: " + t);
            }
        }
        return out;
    }

    /**
     * Exit of Level.getBiome(int, int), called only when identityOn: the identity of the terrain biome recorded there,
     * inside an identity context opened at the current generation depth, on SurfaceLevel, CaveLevel and DeepCaveLevel
     * exactly (client or server); the terrain everywhere else (mobs, music, fishing, crates, spawn items, journal...).
     */
    public static Biome identityBiome(Level level, Biome terrain) {
        if (OPEN.get() == 0 || terrain == null || level == null) return terrain;
        State s = STATE.get();
        if (s.open == 0 || s.contexts[s.open - 1] != s.depth) return terrain;
        Class<?> c = level.getClass();
        if (c != SurfaceLevel.class && c != CaveLevel.class && c != DeepCaveLevel.class) return terrain;
        Biome[] byTerrain = identityByTerrain;
        int t = terrain.getID();
        Biome identity = t >= 0 && t < byTerrain.length ? byTerrain[t] : null;
        return identity == null ? terrain : identity;
    }

    /** Identity contexts open on this thread (self test). */
    public static int openContexts() {
        return STATE.get().open;
    }

    /** Swap depth on this thread (self test). */
    public static int generating() {
        return STATE.get().depth;
    }

    /** Generations that turned the swap on in this session (self test). */
    public static int entered() {
        return ENTERED.get();
    }

}
