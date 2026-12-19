package srs.random;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import necesse.engine.network.client.Client;
import necesse.engine.registries.ItemRegistry;
import necesse.gfx.gameTexture.GameTexture;
import necesse.gfx.res.ResourceEncoder;
import necesse.inventory.item.Item;
import necesse.inventory.item.armorItem.ArmorItem;
import org.lwjgl.BufferUtils;
import srs.core.Reflect;
import srs.core.Rotation;
import srs.core.SRS;
import srs.core.SeedRandom;
import srs.core.Spoiler;

/**
 * Feature 13: swaps texture files.
 * <p>
 * Textures are grouped into families by name: "zombie", "zombiearms_left", "zombiearms_right" and "zombie_shadow"
 * are one family with the parts "", "arms_left", "arms_right" and "_shadow". Whole families are swapped with other
 * families from the same folder whose main texture has exactly the same pixel size, and every part is replaced by
 * the same part of the new family (only when that part exists with the same size). This way a mob becomes another
 * mob as a whole, an armor sheet another armor sheet, an item icon another item icon.
 * <p>
 * With rotation on, the seed makes 3 complete sets of swaps. Textures load with the first; every 6 minutes of world
 * play time the pictures of the textures the game holds are replaced with the next set's (same sizes by construction).
 * {@link VisualReload} carries the new pictures into what the game built from them (atlases, copies, recolors).
 * <p>
 * The groups (13d, {@link VisualGroups}) swap files outside the folders: trees, walls, tiles, particles... In the modes
 * any and anyresize every chosen texture swaps with any other and the new picture is fitted into the original's size.
 */
public final class VisualRandomizer {

    /** The mask part of a family (a bed's, a mount's...): it only swaps with another family's mask. */
    private static final String MASK = "_mask";
    private static final Pattern PART = Pattern.compile("^(.+?)(_?arms_left|_?arms_right|_shadow|_front|_back|_glow|_mask|_left|_right|_top|_bottom|_head|_body|_feet|_light|_lights)$");

    /** The swaps textures are loaded with (variant 0). */
    private static final Map<String, String> mapping = new HashMap<>();
    /** Variants 1 and 2 when rotation is on. */
    private static final List<Map<String, String>> variants = new ArrayList<>();
    /** Every path some variant swaps. */
    private static final Set<String> tracked = new HashSet<>();
    /** Requested path -> the texture object the game holds for it, whose pixels the rotation replaces. */
    private static final Map<String, GameTexture> held = new HashMap<>();
    /** The same, the other way around (by identity). */
    private static final Map<GameTexture, String> heldKeys = new IdentityHashMap<>();
    /** Requested path -> path whose pixels that texture currently shows. */
    private static final Map<String, String> shown = new HashMap<>();
    private static int currentVariant;
    private static volatile Thread decoder;
    private static volatile List<Decoded> decoded;
    /** Hair and eye textures the decoder built for the same switch (written before decoded). */
    private static volatile VisualLook.Prebuilt decodedLook;
    private static int decodingVariant = -1;
    private static boolean built;
    /** Modes any and anyresize: textures load their own file and get the new picture fitted into their own size. */
    private static boolean compose;
    /** Textures that already got their new picture (identity), so a cache hit doesn't fit it again. */
    private static final Set<GameTexture> composed = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());

    private VisualRandomizer() {
    }

    public static synchronized void build() {
        if (built) return;
        built = true;
        mapping.clear();
        variants.clear();
        tracked.clear();
        boolean bugged = SRS.settings().funnyBuggedSwap;
        if ((!SRS.settings().visuals && !bugged) || !ResourceEncoder.isLoaded()) return;
        Set<String> folders = selectedFolders();
        Set<String> groups = selectedGroups();
        String mode = mode();
        compose = !mode.equals("groups");

        // folder -> family base -> part -> file info
        Map<String, Map<String, Map<String, Tex>>> families = new HashMap<>();
        // group -> "folder/base" -> part -> file info (13d)
        Map<String, Map<String, Map<String, Tex>>> groupFamilies = new HashMap<>();
        for (Map.Entry<String, ?> entry : ResourceEncoder.getAllFiles()) {
            String path = entry.getKey();
            if (!path.endsWith(".png")) continue;
            int slash = path.lastIndexOf('/');
            if (slash < 0) continue;
            String folder = path.substring(0, slash);
            String name = path.substring(slash + 1, path.length() - 4);
            if (VisualGroups.isTechnical(folder, name)) continue;
            if (!matchesFolder(folder, folders) && !(bugged && isMobFolder(folder))) {
                if (!groups.isEmpty()) addToGroup(path, folder, name, groups, groupFamilies);
                continue;
            }
            String base = name;
            String part = "";
            Matcher m = PART.matcher(name);
            if (m.matches()) {
                base = m.group(1);
                part = m.group(2).startsWith("_") || !m.group(2).startsWith("arms") ? m.group(2) : "_" + m.group(2);
                part = part.replace("__", "_");
            }
            if (SRS.isItemExcluded(base) || SRS.isMobExcluded(base)) continue;
            int[] size = pngSize(path);
            if (size == null) continue;
            families.computeIfAbsent(folder, k -> new HashMap<>()).computeIfAbsent(base, k -> new HashMap<>())
                    .put(part, new Tex(path, size[0] + "x" + size[1]));
        }

        // Armor sheets are only swapped within the same slot, so a helmet never turns into boots
        Map<String, String> armorSlot = new HashMap<>();
        for (Item item : ItemRegistry.getItems()) {
            if (item instanceof ArmorItem && ((ArmorItem) item).textureName != null && ((ArmorItem) item).armorType != null) {
                armorSlot.put(((ArmorItem) item).textureName, ((ArmorItem) item).armorType.name());
            }
        }

        boolean rotation = SRS.settings().visualRotation;
        for (int v = 0; v < (rotation ? Rotation.VARIANTS : 1); v++) {
            Map<String, String> variant = v == 0 ? mapping : new HashMap<>();
            List<String> lines = Spoiler.section(Rotation.sectionTitle("13", "Visuais", "textura original -> textura mostrada", rotation, v));
            if (v == 0 && rotation) {
                lines.add("Rotacao ligada: as " + Rotation.VARIANTS + " opcoes se alternam a cada " + (Rotation.MILLIS / 60000) + " minutos de jogo.");
            }
            if (bugged) lines.add("Troca Bugada Divertida ligada: as partes dos mobs ([bugada]) trocam separadas umas das outras.");
            if (compose) {
                if (v == 0) lines.add("Modo " + mode + (mode.equals("any") ? ": a imagem nova fica do tamanho dela, cortada ou com sobra vazia." : ": a imagem nova e redimensionada para o tamanho da original."));
                buildAnyVariant(v, variant, families, groupFamilies, bugged, lines);
            } else {
                buildVariant(v, variant, families, armorSlot, bugged, lines);
                buildGroupVariant(v, variant, groupFamilies, lines);
            }
            if (v > 0) variants.add(variant);
        }
        if (rotation) {
            tracked.addAll(mapping.keySet());
            for (Map<String, String> variant : variants) tracked.addAll(variant.keySet());
        }
        SRS.log("Visual randomizer swapped " + mapping.size() + " textures" + (rotation ? " (" + Rotation.VARIANTS + " rotating variants)" : ""));
    }

    /** One complete set of swaps. Variant 0 uses the original keys, so seeds without rotation keep their visuals. */
    private static void buildVariant(int v, Map<String, String> out, Map<String, Map<String, Map<String, Tex>>> families,
                                     Map<String, String> armorSlot, boolean bugged, List<String> lines) {
        String suffix = Rotation.keySuffix(v);
        List<String> folderNames = new ArrayList<>(families.keySet());
        Collections.sort(folderNames);
        for (String folder : folderNames) {
            Map<String, Map<String, Tex>> byBase = families.get(folder);
            if (bugged && isMobFolder(folder)) {
                swapPartsSeparately("visuals-bugged" + suffix + ":", folder, byBase, out, lines);
                continue;
            }
            // Families only swap with families made of the same parts with the same sizes
            Map<String, List<String>> groups = new HashMap<>();
            for (Map.Entry<String, Map<String, Tex>> e : byBase.entrySet()) {
                String key = signature(e.getValue());
                if (folder.startsWith("player/armor")) key += "|" + armorSlot.getOrDefault(e.getKey(), "?");
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(e.getKey());
            }
            List<String> groupKeys = new ArrayList<>(groups.keySet());
            Collections.sort(groupKeys);
            for (String size : groupKeys) {
                List<String> bases = groups.get(size);
                if (bases.size() < 2) continue;
                Map<String, String> perm = SeedRandom.permutation("visuals" + suffix + ":" + folder + "|" + size, bases);
                List<String> sorted = new ArrayList<>(bases);
                Collections.sort(sorted);
                for (String base : sorted) {
                    String target = perm.get(base);
                    if (target.equals(base)) continue;
                    Map<String, Tex> from = byBase.get(base);
                    Map<String, Tex> to = byBase.get(target);
                    List<String> parts = new ArrayList<>(from.keySet());
                    Collections.sort(parts);
                    for (String part : parts) {
                        Tex a = from.get(part);
                        Tex b = to.get(part);
                        out.put(a.path, b.path);
                        lines.add(a.path + " -> " + b.path);
                    }
                }
            }
        }
    }

    /** The extra groups (13d) that are on. They need visuals on. */
    private static Set<String> selectedGroups() {
        if (!SRS.settings().visuals) return Collections.emptySet();
        Set<String> out = new HashSet<>();
        Set<String> chosen = SRS.parseList(SRS.settings().visualFolders);
        for (String key : VisualGroups.KEYS) {
            if (chosen.contains(key)) out.add(key);
        }
        return out;
    }

    /** The chosen entries of visualFolders that are folders (items, mobs...), not groups. */
    private static Set<String> selectedFolders() {
        if (!SRS.settings().visuals) return Collections.emptySet();
        Set<String> out = new HashSet<>(SRS.parseList(SRS.settings().visualFolders));
        for (String key : VisualGroups.KEYS) out.remove(key);
        return out;
    }

    /** any, anyresize or groups (an unknown value counts as the default, groups). */
    public static String mode() {
        String mode = SRS.settings().visualMode == null ? "" : SRS.settings().visualMode.trim().toLowerCase();
        return mode.equals("any") || mode.equals("anyresize") ? mode : "groups";
    }

    /**
     * Modes any and anyresize: every family of every chosen folder and group (mob parts on their own with the Funny
     * Bugged Swap) swaps with any other, whatever its size. A part takes the same part of the new family, or its main
     * picture (else its first part that isn't a mask) when it has no such part. A mask only takes the new family's
     * mask and otherwise keeps its own file. Both modes share the swaps: only the way the picture is fitted differs.
     */
    private static void buildAnyVariant(int v, Map<String, String> out, Map<String, Map<String, Map<String, Tex>>> families,
                                        Map<String, Map<String, Map<String, Tex>>> groupFamilies, boolean bugged, List<String> lines) {
        String suffix = Rotation.keySuffix(v);
        Map<String, Map<String, Tex>> pool = new HashMap<>();
        Map<String, List<String>> buggedParts = new HashMap<>();
        for (Map.Entry<String, Map<String, Map<String, Tex>>> folder : families.entrySet()) {
            for (Map.Entry<String, Map<String, Tex>> family : folder.getValue().entrySet()) {
                if (bugged && isMobFolder(folder.getKey())) {
                    for (Map.Entry<String, Tex> part : family.getValue().entrySet()) {
                        buggedParts.computeIfAbsent(part.getKey(), k -> new ArrayList<>()).add(part.getValue().path);
                    }
                } else {
                    pool.put(folder.getKey() + "/" + family.getKey(), family.getValue());
                }
            }
        }
        for (Map<String, Map<String, Tex>> group : groupFamilies.values()) pool.putAll(group);

        if (pool.size() > 1) {
            Map<String, String> perm = SeedRandom.permutation("visuals" + suffix + ":any", new ArrayList<>(pool.keySet()));
            List<String> sorted = new ArrayList<>(pool.keySet());
            Collections.sort(sorted);
            for (String key : sorted) {
                String target = perm.get(key);
                if (target.equals(key)) continue;
                Map<String, Tex> from = pool.get(key);
                Map<String, Tex> to = pool.get(target);
                // fallback parts: never a mask, which drawn as a picture is a solid block
                List<String> toParts = new ArrayList<>();
                for (String p : to.keySet()) {
                    if (!p.equals(MASK)) toParts.add(p);
                }
                Collections.sort(toParts);
                List<String> parts = new ArrayList<>(from.keySet());
                Collections.sort(parts);
                for (String part : parts) {
                    Tex b = to.get(part);
                    // a mask only takes the new family's mask; without one it keeps its own file
                    if (b == null && part.equals(MASK)) continue;
                    if (b == null) b = to.get("");
                    if (b == null && !toParts.isEmpty()) b = to.get(toParts.get(0));
                    if (b == null) continue;
                    Tex a = from.get(part);
                    out.put(a.path, b.path);
                    lines.add("[qualquer] " + a.path + " -> " + b.path);
                }
            }
        }
        // Funny Bugged Swap: every mob part swaps with the same part of any mob, whatever its size
        List<String> partNames = new ArrayList<>(buggedParts.keySet());
        Collections.sort(partNames);
        for (String part : partNames) {
            List<String> files = buggedParts.get(part);
            if (files.size() < 2) continue;
            Map<String, String> perm = SeedRandom.permutation("visuals-bugged" + suffix + ":any|" + part, files);
            List<String> sorted = new ArrayList<>(files);
            Collections.sort(sorted);
            for (String f : sorted) {
                String to = perm.get(f);
                if (to.equals(f)) continue;
                out.put(f, to);
                lines.add("[bugada] " + f + " -> " + to);
            }
        }
    }

    private static void addToGroup(String path, String folder, String name, Set<String> groups, Map<String, Map<String, Map<String, Tex>>> out) {
        String base = name;
        String part = "";
        Matcher m = VisualGroups.PART.matcher(name);
        if (m.matches()) {
            base = m.group(1);
            part = m.group(2).startsWith("_") ? m.group(2) : "_" + m.group(2);
        }
        String group = VisualGroups.groupOf(folder, base);
        if (group == null || !groups.contains(group) || SRS.isItemExcluded(base) || SRS.isMobExcluded(base)) return;
        int[] size = pngSize(path);
        if (size == null) return;
        out.computeIfAbsent(group, k -> new HashMap<>()).computeIfAbsent(folder + "/" + base, k -> new HashMap<>())
                .put(part, new Tex(path, size[0] + "x" + size[1]));
    }

    /** The extra groups (13d): whole families swap with families of the same group made of the same parts and sizes. */
    private static void buildGroupVariant(int v, Map<String, String> out, Map<String, Map<String, Map<String, Tex>>> groupFamilies, List<String> lines) {
        String suffix = Rotation.keySuffix(v);
        for (String group : VisualGroups.KEYS) {
            Map<String, Map<String, Tex>> byBase = groupFamilies.get(group);
            if (byBase == null) continue;
            Map<String, List<String>> bySignature = new HashMap<>();
            for (Map.Entry<String, Map<String, Tex>> e : byBase.entrySet()) {
                String sig = signature(e.getValue());
                if (VisualGroups.perFolder(group)) sig = e.getKey().substring(0, e.getKey().lastIndexOf('/')) + "|" + sig;
                bySignature.computeIfAbsent(sig, k -> new ArrayList<>()).add(e.getKey());
            }
            List<String> signatures = new ArrayList<>(bySignature.keySet());
            Collections.sort(signatures);
            for (String sig : signatures) {
                List<String> bases = bySignature.get(sig);
                if (bases.size() < 2) continue;
                Map<String, String> perm = SeedRandom.permutation("visuals" + suffix + ":group:" + group + "|" + sig, bases);
                List<String> sorted = new ArrayList<>(bases);
                Collections.sort(sorted);
                for (String base : sorted) {
                    String target = perm.get(base);
                    if (target.equals(base)) continue;
                    Map<String, Tex> from = byBase.get(base);
                    Map<String, Tex> to = byBase.get(target);
                    List<String> parts = new ArrayList<>(from.keySet());
                    Collections.sort(parts);
                    for (String part : parts) {
                        Tex a = from.get(part);
                        Tex b = to.get(part);
                        out.put(a.path, b.path);
                        lines.add("[" + group + "] " + a.path + " -> " + b.path);
                    }
                }
            }
        }
    }

    /**
     * Troca Bugada Divertida: every part (body, left arm, right arm, shadow...) swaps on its own with the same part of
     * other mobs of the same size, so a mob can end up with a slime's body and a zombie's arms.
     */
    private static void swapPartsSeparately(String keyPrefix, String folder, Map<String, Map<String, Tex>> byBase, Map<String, String> out,
                                            List<String> lines) {
        Map<String, List<String>> groups = new HashMap<>();
        for (Map<String, Tex> parts : byBase.values()) {
            for (Map.Entry<String, Tex> part : parts.entrySet()) {
                groups.computeIfAbsent(part.getKey() + "|" + part.getValue().size, k -> new ArrayList<>()).add(part.getValue().path);
            }
        }
        List<String> keys = new ArrayList<>(groups.keySet());
        Collections.sort(keys);
        for (String key : keys) {
            List<String> files = groups.get(key);
            if (files.size() < 2) continue;
            Map<String, String> perm = SeedRandom.permutation(keyPrefix + folder + "|" + key, files);
            List<String> sorted = new ArrayList<>(files);
            Collections.sort(sorted);
            for (String f : sorted) {
                String to = perm.get(f);
                if (to.equals(f)) continue;
                out.put(f, to);
                lines.add("[bugada] " + f + " -> " + to);
            }
        }
    }

    private static boolean isMobFolder(String folder) {
        return folder.equals("mobs") || folder.startsWith("mobs/");
    }

    private static String signature(Map<String, Tex> parts) {
        List<String> keys = new ArrayList<>(parts.keySet());
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('=').append(parts.get(k).size).append(';');
        return sb.toString();
    }

    private static boolean matchesFolder(String folder, Set<String> folders) {
        for (String f : folders) {
            if (folder.equals(f) || folder.startsWith(f + "/")) return true;
        }
        return false;
    }

    private static int[] pngSize(String path) {
        try {
            byte[] b = ResourceEncoder.getResourceBytes(path);
            if (b.length < 24) return null;
            int w = ((b[16] & 0xff) << 24) | ((b[17] & 0xff) << 16) | ((b[18] & 0xff) << 8) | (b[19] & 0xff);
            int h = ((b[20] & 0xff) << 24) | ((b[21] & 0xff) << 16) | ((b[22] & 0xff) << 8) | (b[23] & 0xff);
            return new int[]{w, h};
        } catch (Exception e) {
            return null;
        }
    }

    /** Called from the GameTexture.fromFileRawUnknown patch. In the modes any and anyresize nothing is remapped. */
    public static String remap(String filePath, boolean outsideGame) {
        if (outsideGame || filePath == null || !SRS.settingsApplied() || (!SRS.settings().visuals && !SRS.settings().funnyBuggedSwap)) return filePath;
        if (!built) build();
        if (mapping.isEmpty() || compose) return filePath;
        String key = filePath.endsWith(".png") ? filePath : filePath + ".png";
        String to = mapping.get(key);
        return to == null ? filePath : to;
    }

    /**
     * Called from the GameTexture.fromFileRawUnknown patch with the path the game asked for and what it got back.
     * In the modes any and anyresize the texture loaded its own file; here it gets the new picture, fitted into its
     * own size. Its size never changes: game code divides by texture sizes everywhere (sprite counts, animation
     * frames), and a smaller texture would crash it.
     */
    public static void onLoaded(String requested, GameTexture texture, boolean outsideGame) {
        if (outsideGame || requested == null || texture == null) return;
        String key = requested.endsWith(".png") ? requested : requested + ".png";
        if (compose) {
            String to = mapping.get(key);
            if (to != null) composeOnce(key, to, texture);
        }
        if (tracked.isEmpty() || !tracked.contains(key)) return;
        VisualReload.recordOwner(key);
        synchronized (held) {
            if (held.containsKey(key)) return;
            held.put(key, texture);
            heldKeys.put(texture, key);
            shown.put(key, mapping.getOrDefault(key, key));
        }
    }

    private static void composeOnce(String key, String to, GameTexture texture) {
        synchronized (composed) {
            if (!composed.add(texture)) return;
        }
        int width = texture.getWidth();
        int height = texture.getHeight();
        if (width <= 0 || height <= 0) return;
        try {
            ByteBuffer pixels = fit(new GameTexture("srs " + to, ResourceEncoder.getResourceBytes(to)), width, height);
            setPixels(texture, pixels);
        } catch (Throwable t) {
            SRS.warn("Visual randomizer could not put " + to + " in " + key + ": " + t);
        }
    }

    /**
     * The picture of a decoded texture at the given size. anyresize scales it (nearest pixel when growing, the average
     * of the covered pixels when shrinking, so a big sheet becomes a recognizable miniature); any puts it at the top
     * left as it is, cut where it's bigger and transparent where it's smaller.
     */
    static ByteBuffer fit(GameTexture source, int width, int height) {
        int sw = source.getWidth();
        int sh = source.getHeight();
        ByteBuffer src = source.buffer;
        ByteBuffer out = BufferUtils.createByteBuffer(width * height * 4);
        if (sw == width && sh == height) {
            for (int i = 0; i < width * height * 4; i++) out.put(i, src.get(i));
            return out;
        }
        if (!mode().equals("anyresize")) {
            int w = Math.min(width, sw);
            int h = Math.min(height, sh);
            for (int y = 0; y < h; y++) {
                for (int i = 0; i < w * 4; i++) out.put((y * width) * 4 + i, src.get((y * sw) * 4 + i));
            }
            return out;
        }
        for (int y = 0; y < height; y++) {
            int y0 = (int) ((long) y * sh / height);
            int y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * sh / height));
            for (int x = 0; x < width; x++) {
                int x0 = (int) ((long) x * sw / width);
                int x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * sw / width));
                int o = (x + y * width) * 4;
                if ((x1 - x0) * (y1 - y0) == 1) {
                    int s = (x0 + y0 * sw) * 4;
                    for (int c = 0; c < 4; c++) out.put(o + c, src.get(s + c));
                    continue;
                }
                // Alpha-weighted average, so transparent pixels don't darken the edges
                long r = 0;
                long g = 0;
                long b = 0;
                long a = 0;
                int n = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int s = (sx + sy * sw) * 4;
                        int alpha = src.get(s + 3) & 0xff;
                        r += (src.get(s) & 0xff) * alpha;
                        g += (src.get(s + 1) & 0xff) * alpha;
                        b += (src.get(s + 2) & 0xff) * alpha;
                        a += alpha;
                        n++;
                    }
                }
                if (a > 0) {
                    out.put(o, (byte) (r / a));
                    out.put(o + 1, (byte) (g / a));
                    out.put(o + 2, (byte) (b / a));
                }
                out.put(o + 3, (byte) (a / n));
            }
        }
        return out;
    }

    /** Puts new pixels (RGBA, the texture's own size) into a texture, the way GameTexture.tryReloadTexture does. */
    static void setPixels(GameTexture texture, ByteBuffer pixels) {
        boolean wasFinal = texture.isFinal();
        // A final texture only lives on the GPU; it gets the new pixels and is uploaded again
        if (wasFinal) Reflect.set(GameTexture.class, texture, "isFinal", false);
        pixels.position(0);
        texture.buffer = pixels;
        texture.resetTexture();
        if (wasFinal) texture.makeFinal();
    }

    /** Test only: the raw pixels (fitted in the modes any and anyresize) of the file a texture shows now. */
    static ByteBuffer shownPixels(String key, int width, int height) throws java.io.IOException {
        String path;
        synchronized (held) {
            path = shown.containsKey(key) ? shown.get(key) : mapping.getOrDefault(key, key);
        }
        if (!compose && !held.containsKey(key) && mapping.containsKey(key)) return null;
        GameTexture decoded = new GameTexture("srs-test " + path, ResourceEncoder.getResourceBytes(path));
        if (compose || decoded.getWidth() != width || decoded.getHeight() != height) return fit(decoded, width, height);
        return decoded.buffer;
    }

    // ===== Rotation (13c) =====

    /** Whether the rotation is on and has textures to rotate. */
    static boolean rotating() {
        return !tracked.isEmpty();
    }

    /** Every texture object the rotation keeps up to date. */
    static List<GameTexture> heldTextures() {
        synchronized (held) {
            return new ArrayList<>(held.values());
        }
    }

    /** The path a texture object the rotation keeps up to date was asked for, or null. */
    static String heldKey(GameTexture texture) {
        synchronized (held) {
            return heldKeys.get(texture);
        }
    }

    private static Map<String, String> variant(int v) {
        return v == 0 ? mapping : variants.get(v - 1);
    }

    /**
     * Called every client frame on the render thread. The variant follows the world's play time, so everyone in a
     * multiplayer world sees the same one. Textures for the next variant are decoded on a background thread and
     * uploaded here once they're ready (only the textures whose picture actually changes).
     */
    public static void tickRotation(Client client) {
        if (tracked.isEmpty() || client == null || client.worldEntity == null) return;
        try {
            rotate(client);
            VisualSelfTest.tick(client);
        } catch (Throwable t) {
            // A failing rotation must never take the game down: it stops and the current pictures stay
            tracked.clear();
            SRS.warn("Visual rotation stopped: " + t);
        }
    }

    private static void rotate(Client client) {
        VisualReload.freezeOwners();
        int wanted = Rotation.variantAt(client.worldEntity.getTime());
        List<Decoded> ready = decoded;
        if (ready != null) {
            decoded = null;
            decoder = null;
            apply(ready, decodedLook);
            currentVariant = decodingVariant;
        }
        if (wanted == currentVariant || decoder != null) return;
        final int target = wanted;
        final Map<String, String> swaps = variant(target);
        final List<Map.Entry<String, GameTexture>> jobs = new ArrayList<>();
        synchronized (held) {
            for (Map.Entry<String, GameTexture> e : held.entrySet()) {
                if (!swaps.getOrDefault(e.getKey(), e.getKey()).equals(shown.get(e.getKey()))) jobs.add(e);
            }
        }
        decodingVariant = target;
        Thread thread = new Thread(() -> {
            List<Decoded> out = new ArrayList<>();
            for (Map.Entry<String, GameTexture> e : jobs) {
                String path = swaps.getOrDefault(e.getKey(), e.getKey());
                try {
                    GameTexture pixels = new GameTexture("srs-rotation " + path, ResourceEncoder.getResourceBytes(path));
                    GameTexture texture = e.getValue();
                    if (compose) {
                        // Every variant is fitted into the size the texture has had since it loaded
                        out.add(new Decoded(e.getKey(), path, texture, fit(pixels, texture.getWidth(), texture.getHeight()),
                                texture.getWidth(), texture.getHeight()));
                    } else {
                        out.add(new Decoded(e.getKey(), path, texture, pixels.buffer, pixels.getWidth(), pixels.getHeight()));
                    }
                } catch (Throwable t) {
                    SRS.warn("Visual rotation could not read " + path + ": " + t);
                }
            }
            // Hair, face features, eyes, skin and achievement icons are built here too, off the render thread
            Map<String, VisualLook.Picture> pictures = new HashMap<>();
            for (Decoded d : out) {
                if (d.requested.startsWith("player/") || d.requested.startsWith("achievements/")) {
                    pictures.put(d.requested, new VisualLook.Picture(d.pixels, d.width, d.height));
                }
            }
            VisualLook.Prebuilt look = pictures.isEmpty() ? null : VisualLook.prebuild(pictures);
            if (look != null && !look.pixels.isEmpty()) {
                // The skin gets its recolored pixels instead of the file's (GameSkin recolors the picture itself)
                for (int i = 0; i < out.size(); i++) {
                    Decoded d = out.get(i);
                    ByteBuffer recolored = look.pixels.get(d.requested);
                    if (recolored != null) out.set(i, new Decoded(d.requested, d.path, d.texture, recolored, d.width, d.height));
                }
            }
            decodedLook = look;
            decoded = out;
        }, "SRS visual rotation");
        thread.setDaemon(true);
        decoder = thread;
        thread.start();
    }

    /** Puts the decoded pictures into the textures the game holds. */
    private static void apply(List<Decoded> ready, VisualLook.Prebuilt look) {
        long start = System.nanoTime();
        int done = 0;
        Set<String> changed = new HashSet<>();
        for (Decoded d : ready) {
            GameTexture texture = d.texture;
            if (texture.getWidth() != d.width || texture.getHeight() != d.height) continue;
            try {
                // Pieces of an atlas (walls, logic gates, particles) are drawn from the atlas, not from the texture
                VisualReload.writeSections(texture, d.pixels, d.width, d.height);
                setPixels(texture, d.pixels);
                synchronized (held) {
                    shown.put(d.requested, d.path);
                }
                changed.add(d.requested);
                done++;
            } catch (Throwable t) {
                SRS.warn("Visual rotation could not update " + d.requested + ": " + t);
            }
        }
        SRS.log("Visual rotation: option " + (decodingVariant + 1) + " of " + Rotation.VARIANTS + " (" + done + " textures changed in "
                + (System.nanoTime() - start) / 1000000 + " ms)");
        // Textures the game copied, recolored or packed while loading are rebuilt from the new pictures
        Set<String> prebuilt = look == null ? Collections.<String>emptySet() : look.handled;
        VisualLook.apply(look);
        VisualReload.afterSwap(changed, prebuilt, currentVariant, decodingVariant);
        SRS.log("Visual rotation: switch done in " + (System.nanoTime() - start) / 1000000 + " ms");
        VisualSelfTest.afterSwitch(decodingVariant);
    }

    private static class Decoded {
        final String requested;
        final String path;
        final GameTexture texture;
        final ByteBuffer pixels;
        final int width;
        final int height;

        Decoded(String requested, String path, GameTexture texture, ByteBuffer pixels, int width, int height) {
            this.requested = requested;
            this.path = path;
            this.texture = texture;
            this.pixels = pixels;
            this.width = width;
            this.height = height;
        }
    }

    private static class Tex {
        final String path;
        final String size;

        Tex(String path, String size) {
            this.path = path;
            this.size = size;
        }
    }

}
