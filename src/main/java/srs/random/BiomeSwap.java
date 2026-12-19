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

    /** Identities that are never drawn (decided by a later task). */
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

    /** biomes: same as the terrain. allbiomes: one draw per surface origin; forest (the spawn biome) only among the surface 5. */
    public static Map<String, String> identityMap(long seed, String mode) {
        if (!WorldGenPools.ALL_BIOMES.equals(mode)) return terrainMap(seed);
        Map<String, String> out = new TreeMap<>();
        for (String origin : SURFACE) {
            List<String> pool = new ArrayList<>("forest".equals(origin) ? SURFACE : ALL_CANDIDATES);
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

}
