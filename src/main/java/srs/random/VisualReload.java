package srs.random;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import necesse.engine.GlobalData;
import necesse.engine.achievements.AchievementManager;
import necesse.engine.registries.ItemRegistry;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.TileRegistry;
import necesse.gfx.GameEyes;
import necesse.gfx.GameHair;
import necesse.gfx.GameResources;
import necesse.gfx.GameSkin;
import necesse.gfx.gameTexture.GameTexture;
import necesse.gfx.gameTexture.GameTextureSection;
import necesse.gfx.gameTexture.SharedGameTexture;
import necesse.inventory.item.Item;
import necesse.inventory.item.placeableItem.objectItem.CustomObjectItem;
import necesse.inventory.item.placeableItem.objectItem.ObjectItem;
import necesse.inventory.item.placeableItem.tileItem.TileItem;
import necesse.level.gameObject.GameObject;
import necesse.level.gameObject.ObjectDamagedTextureArray;
import necesse.level.gameTile.GameTile;
import org.lwjgl.opengl.GL11;
import srs.core.Reflect;
import srs.core.SRS;

/**
 * Feature 13c for textures the game doesn't draw directly. The rotation replaces the pixels of the textures the game
 * loaded; that is enough when the game draws those textures, but not when it:
 * <ul>
 *     <li>packs them into a shared atlas ({@code SharedGameTexture}: walls, logic gates, particles, tiles), or</li>
 *     <li>builds other textures from them while loading (crop stages, grass, ores on rocks, beds, tiles, achievement
 *     icons, recolored hair, eyes and skin).</li>
 * </ul>
 * Atlas pieces are rewritten in place on the GPU. Built textures are rebuilt by running the game's own loader again
 * (an object's {@code loadTextures}, the tiles and their atlas, the player look, the achievements) right after the
 * pixels changed, so it reads the new pictures. The textures a rebuild replaces are retired: their pixels go back to
 * memory and their GPU texture is deleted, so a rotation never leaks video memory, and anything still holding one can
 * still draw it.
 * <p>
 * Everything here runs on the render thread, from {@link VisualRandomizer#tickRotation}.
 */
public final class VisualReload {

    /** Requested path -> object classes whose loadTextures asked for it (objects, particles and tiles: pressure plates copy a tile). */
    private static final Map<String, Set<String>> owners = new HashMap<>();
    /** Atlas pieces of the tracked textures, by texture (identity). */
    private static final Map<GameTexture, List<GameTextureSection>> sections = new IdentityHashMap<>();
    /** The same by atlas, for handing a rebuilt object its old piece of that atlas. */
    private static final Map<SharedGameTexture, Map<GameTexture, GameTextureSection>> atlasPieces = new IdentityHashMap<>();
    /** Stand-ins handed out when a rebuilt object adds a texture the atlas never had; its old field is put back after. */
    private static final Set<GameTextureSection> placeholders = Collections.newSetFromMap(new IdentityHashMap<GameTextureSection, Boolean>());
    /** Objects whose rebuild changed nothing: they draw the loaded textures, so they're never rebuilt again. */
    private static final Set<GameObject> direct = Collections.newSetFromMap(new IdentityHashMap<GameObject, Boolean>());
    /** Objects whose loader threw: never rebuilt again. */
    private static final Set<GameObject> broken = Collections.newSetFromMap(new IdentityHashMap<GameObject, Boolean>());
    private static final Set<String> disabled = new HashSet<>();
    private static boolean ownersFrozen;
    private static boolean reloading;

    private VisualReload() {
    }

    // ===== Bookkeeping while the game loads =====

    /** Called when a tracked texture is loaded: remembers which object class asked for it. */
    static void recordOwner(String key) {
        if (ownersFrozen || !(key.startsWith("objects/") || key.startsWith("particles/") || key.startsWith("tiles/"))) return;
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if (!frame.getMethodName().equals("loadTextures")) continue;
            String name = frame.getClassName();
            if (!name.startsWith("necesse.level.gameObject.") && !isObjectClass(name)) continue;
            synchronized (owners) {
                owners.computeIfAbsent(key, k -> new HashSet<>()).add(name);
            }
            return;
        }
    }

    private static final Map<String, Boolean> objectClasses = new HashMap<>();

    /** Whether a class (of another mod, say) is a GameObject. */
    private static boolean isObjectClass(String name) {
        synchronized (objectClasses) {
            Boolean known = objectClasses.get(name);
            if (known == null) {
                try {
                    known = GameObject.class.isAssignableFrom(Class.forName(name, false, GameObject.class.getClassLoader()));
                } catch (Throwable t) {
                    known = false;
                }
                objectClasses.put(name, known);
            }
            return known;
        }
    }

    /** The game finished loading: loads from now on are the rebuilds' own. */
    static void freezeOwners() {
        ownersFrozen = true;
    }

    /**
     * Called from the SharedGameTexture.addTexture patch when a texture was added to an atlas. With rotation on, every
     * piece of the atlases that are generated once (walls, logic gates, particles) is remembered, so a rebuilt object
     * can get its piece back ({@link #reuseSection}) and a rotated texture can be rewritten in it.
     */
    public static void onAtlasAdd(SharedGameTexture atlas, GameTexture texture, GameTextureSection section) {
        if (texture == null || section == null || reloading || !VisualRandomizer.rotating()) return;
        // Tiles are rebuilt with their whole atlas, never patched piece by piece
        if (atlas == GameTile.tileTextures) return;
        sections.computeIfAbsent(texture, k -> new ArrayList<>()).add(section);
        atlasPieces.computeIfAbsent(atlas, k -> new IdentityHashMap<>()).putIfAbsent(texture, section);
    }

    /**
     * Called on enter of SharedGameTexture.addTexture. A rebuilt object adds its textures to an atlas the game
     * generated at load (tree leaves to the particles, a wall to the walls). The particles' atlas is never closed, so a
     * plain add would hand back a piece that is never generated (no texture, 0 wide: the tree's leaves then crash on
     * nextInt(0)). Instead the object gets its old piece back, which the rotation keeps up to date, or, for a texture
     * the atlas never had, a stand-in (the error texture) that {@link #reloadObjects} replaces with the old field.
     * Null lets the game add the texture (atlases being built, like the tiles' during their rebuild).
     */
    public static GameTextureSection reuseSection(SharedGameTexture atlas, GameTexture texture) {
        if (!reloading || texture == null) return null;
        Map<GameTexture, GameTextureSection> pieces = atlasPieces.get(atlas);
        if (pieces == null) return null;
        GameTextureSection old = pieces.get(texture);
        if (old != null && old.getTexture() != null) return old;
        GameTextureSection placeholder = new GameTextureSection(GameResources.error);
        placeholders.add(placeholder);
        return placeholder;
    }

    // ===== Atlas pieces =====

    /** Writes new pixels (RGBA, width x height) into every atlas piece of a texture. */
    static void writeSections(GameTexture texture, ByteBuffer pixels, int width, int height) {
        List<GameTextureSection> list = sections.get(texture);
        if (list == null || pixels == null) return;
        for (GameTextureSection section : list) {
            GameTexture atlas = section.getTexture();
            if (atlas == null) continue;
            int x = Reflect.<Integer>get(GameTextureSection.class, section, "startX");
            int y = Reflect.<Integer>get(GameTextureSection.class, section, "startY");
            int w = Reflect.<Integer>get(GameTextureSection.class, section, "endX") - x;
            int h = Reflect.<Integer>get(GameTextureSection.class, section, "endY") - y;
            if (w != width || h != height) continue;
            ByteBuffer source = pixels.duplicate();
            source.position(0);
            if (!atlas.isFinal() && atlas.buffer != null) {
                // Still in memory: write the rows and let the game upload it
                byte[] row = new byte[w * 4];
                for (int j = 0; j < h; j++) {
                    source.position(j * w * 4);
                    source.get(row);
                    atlas.buffer.position((x + (y + j) * atlas.getWidth()) * 4);
                    atlas.buffer.put(row);
                }
                atlas.buffer.position(0);
                atlas.resetTexture();
            } else {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas.getTextureID());
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, source);
            }
        }
    }

    // ===== Rebuilds =====

    /**
     * Called after the rotation changed the pixels of these requested paths, switching from one variant to another.
     * Paths in prebuilt (hair and eyes the background thread already built, {@link VisualLook}) are not rebuilt again.
     */
    static void afterSwap(Set<String> changed, Set<String> prebuilt, int from, int to) {
        if (changed.isEmpty()) return;
        boolean objects = false;
        boolean tiles = false;
        boolean hair = false;
        boolean eyes = false;
        List<String> skin = new ArrayList<>();
        boolean achievements = false;
        for (String key : changed) {
            if (prebuilt.contains(key)) continue;
            if (key.startsWith("tiles/")) tiles = true;
            else if (key.startsWith("player/hair/") || key.startsWith("player/facialfeature/")) hair = true;
            else if (key.startsWith("player/eyes/")) eyes = true;
            else if (key.startsWith("player/skin/")) skin.add(key.substring(12, key.length() - 4));
            else if (key.startsWith("achievements/")) achievements = true;
            synchronized (owners) {
                if (owners.containsKey(key)) objects = true;
            }
        }
        reloading = true;
        try {
            if (objects) run("objects", () -> switchObjects(from, to));
            if (tiles) run("tiles", () -> switchTiles(from, to));
            if (!skin.isEmpty()) run("skin", () -> reloadSkin(skin));
            if (hair) run("hair", VisualReload::reloadHair);
            if (eyes) run("eyes", VisualReload::reloadEyes);
            if (achievements) run("achievements", VisualReload::reloadAchievements);
        } finally {
            reloading = false;
        }
    }

    /** Runs one rebuild; one that fails is logged and never tried again (its textures stay as they are). */
    private static void run(String name, Runnable rebuild) {
        if (disabled.contains(name)) return;
        long start = System.nanoTime();
        try {
            rebuild.run();
            SRS.log("Visual rotation: " + name + " in " + (System.nanoTime() - start) / 1000000 + " ms");
        } catch (Throwable t) {
            disabled.add(name);
            SRS.warn("Visual rotation could not rebuild " + name + ", it stops rotating: " + t);
        }
    }

    // ===== Objects and tiles: built once per variant, then switched =====
    //
    // A variant always shows the same pictures, so what the game builds from them is the same every time. Objects
    // (and their item icons) and tiles are built the first time the rotation reaches a variant; the textures and atlas
    // pieces their fields hold are kept per variant, and from then on a switch only puts those fields back. The tiles'
    // atlas is kept as one GPU texture per variant, all of the same layout: the atlas object the game draws with just
    // takes the GPU texture of the variant. Nothing built is retired: the kept variants are the whole cost (3 sets).

    /** Variant -> owner (object or item) -> its fields that hold textures or atlas pieces, with their values. */
    private static final Map<Integer, Map<Object, Map<Field, Object>>> objectStates = new HashMap<>();
    /** The same for the tiles and the tile items. */
    private static final Map<Integer, Map<Object, Map<Field, Object>>> tileStates = new HashMap<>();
    /** Variant -> GPU texture of the tiles' atlas. */
    private static final Map<Integer, Integer> tileAtlasIds = new HashMap<>();

    /** Every object class that asked for a tracked picture, so each variant's state covers the same objects. */
    private static Set<String> allOwnerClasses() {
        Set<String> out = new HashSet<>();
        synchronized (owners) {
            for (Set<String> classes : owners.values()) out.addAll(classes);
        }
        return out;
    }

    private static void switchObjects(int from, int to) {
        Map<Object, Map<Field, Object>> cached = objectStates.get(to);
        if (cached != null) {
            restore(cached);
            return;
        }
        Map<Object, Map<Field, Object>> fromState = objectStates.get(from);
        boolean saveFrom = fromState == null;
        if (saveFrom) fromState = new IdentityHashMap<>();
        Map<Object, Map<Field, Object>> toState = new IdentityHashMap<>();
        Set<String> classes = allOwnerClasses();
        // Damage overlays are cached by path: without clearing, a rebuilt object would get its old one back
        Map<?, ?> damaged = Reflect.get(ObjectDamagedTextureArray.class, null, "loadedTextures");
        damaged.clear();
        Set<GameObject> rebuilt = Collections.newSetFromMap(new IdentityHashMap<GameObject, Boolean>());
        // Old texture -> the one that replaced it in the same field of its object
        Map<GameTexture, GameTexture> replacedBy = new IdentityHashMap<>();
        for (GameObject object : ObjectRegistry.getObjects()) {
            if (direct.contains(object) || broken.contains(object) || !ownedBy(object, classes)) continue;
            Map<Field, Object> fromFields = graphicFields(object);
            Set<GameTexture> before = TextureRefs.of(object);
            Map<Field, Object> oldSections = sectionFields(object);
            Map<Field, Object> oldTextures = fieldsOfType(object, GameTexture.class);
            try {
                object.loadTextures();
            } catch (Throwable t) {
                broken.add(object);
                SRS.warn("Visual rotation could not rebuild " + object.getStringID() + ": " + t);
                setFields(object, fromFields);
                fromState.remove(object);
                continue;
            }
            restorePlaceholders(object, oldSections);
            if (before.equals(TextureRefs.of(object))) {
                direct.add(object);
                fromState.remove(object);
                continue;
            }
            rebuilt.add(object);
            if (saveFrom) fromState.put(object, fromFields);
            toState.put(object, graphicFields(object));
            for (Map.Entry<Field, Object> e : oldTextures.entrySet()) {
                try {
                    Object now = e.getKey().get(object);
                    if (e.getValue() != null && now != e.getValue() && now instanceof GameTexture) replacedBy.put((GameTexture) e.getValue(), (GameTexture) now);
                } catch (Throwable ignored) {
                    // Same as sectionFields
                }
            }
        }
        // Some placeable items draw their icon from the object
        Field icon = Reflect.field(Item.class, "itemTexture");
        for (Item item : ItemRegistry.getItems()) {
            if (!(item instanceof ObjectItem) || !rebuilt.contains(((ObjectItem) item).getObject())) continue;
            GameTexture old = Reflect.get(Item.class, item, "itemTexture");
            GameTexture now = old == null ? null : replacedBy.get(old);
            if (now != null) {
                // The icon is a texture the object made (a crop's seed): it gets the new one. Items made from a
                // texture supplier (CustomObjectItem) can't load their icon twice, so this is the only way for them
                Reflect.set(Item.class, item, "itemTexture", now);
            } else if (!(item instanceof CustomObjectItem)) {
                reloadItemTexture(item);
            }
            if (saveFrom) fromState.put(item, Collections.singletonMap(icon, (Object) old));
            toState.put(item, Collections.singletonMap(icon, (Object) Reflect.get(Item.class, item, "itemTexture")));
        }
        if (saveFrom) objectStates.put(from, fromState);
        objectStates.put(to, toState);
    }

    private static void switchTiles(int from, int to) {
        GameTexture atlas = GameTile.generatedTileTexture;
        Map<Object, Map<Field, Object>> cached = tileStates.get(to);
        Integer cachedId = tileAtlasIds.get(to);
        if (cached != null && cachedId != null && atlas != null) {
            restore(cached);
            Reflect.set(GameTexture.class, atlas, "textureID", cachedId);
            return;
        }
        boolean saveFrom = !tileStates.containsKey(from) && atlas != null;
        Map<Object, Map<Field, Object>> fromState = saveFrom ? tileState() : null;
        int fromId = atlas == null ? 0 : atlas.getTextureID();
        Set<GameTexture> keep = keepSet();

        Built built = buildTiles();
        GameTexture newAtlas = built.atlas;
        if (newAtlas == null) return;
        if (built.failed == 0 && atlas != null && atlas != newAtlas && atlas.getWidth() == newAtlas.getWidth()
                && atlas.getHeight() == newAtlas.getHeight()) {
            // Same layout: the atlas object the game draws with takes the new GPU texture, the old one stays for its variant
            int newId = newAtlas.getTextureID();
            Reflect.set(GameTexture.class, newAtlas, "textureID", 0);
            Reflect.set(GameTexture.class, newAtlas, "generatedTexture", false);
            Reflect.set(GameTexture.class, atlas, "textureID", newId);
            for (GameTextureSection section : built.sections) Reflect.set(GameTextureSection.class, section, "texture", atlas);
            GameTile.generatedTileTexture = atlas;
            if (saveFrom) {
                tileStates.put(from, fromState);
                tileAtlasIds.put(from, fromId);
            }
        } else {
            // Tiles that failed still point at the old atlas, so it's only retired when none did; no variant is kept
            GameTile.generatedTileTexture = newAtlas;
            if (atlas != null && built.failed == 0) retire(atlas);
            tileStates.clear();
            tileAtlasIds.clear();
            SRS.warn("Visual rotation: the tile atlas changed layout, cached tile drawings may show old pictures until they redraw");
        }
        if (built.failed > 0) throw new IllegalStateException(built.failed + " tiles could not be rebuilt");

        // Pictures made only to be packed: nothing but the atlas needs them once it's generated
        Set<GameTexture> after = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
        for (GameTile tile : TileRegistry.getTiles()) after.addAll(TextureRefs.of(tile));
        for (GameTexture texture : built.added) {
            if (texture != null && !keep.contains(texture) && !after.contains(texture)) retire(texture);
        }
        // Tile items draw an icon cut from the tile
        for (Item item : ItemRegistry.getItems()) {
            if (item instanceof TileItem) reloadItemTexture(item);
        }
        if (GameTile.generatedTileTexture == atlas) {
            tileStates.put(to, tileState());
            tileAtlasIds.put(to, atlas.getTextureID());
        }
    }

    /** A fresh tiles' atlas: every tile loaded again into a new SharedGameTexture, then generated. */
    private static Built buildTiles() {
        Built out = new Built();
        GameTile.setupTileTextures();
        SharedGameTexture shared = GameTile.tileTextures;
        for (GameTile tile : TileRegistry.getTiles()) {
            try {
                tile.loadTileTextures();
            } catch (Throwable t) {
                out.failed++;
                SRS.warn("Visual rotation could not rebuild the tile " + tile.getStringID() + ": " + t);
            }
        }
        List<?> entries = Reflect.get(SharedGameTexture.class, shared, "textures");
        for (Object entry : entries) {
            out.added.add(Reflect.<GameTexture>get(entry, "texture"));
            out.sections.add(Reflect.<GameTextureSection>get(entry, "section"));
        }
        out.atlas = shared.generate();
        shared.close();
        return out;
    }

    private static final class Built {
        GameTexture atlas;
        int failed;
        final List<GameTexture> added = new ArrayList<>();
        final List<GameTextureSection> sections = new ArrayList<>();
    }

    /** The graphic fields of every tile and the icons of the tile items, as they are now. */
    private static Map<Object, Map<Field, Object>> tileState() {
        Map<Object, Map<Field, Object>> out = new IdentityHashMap<>();
        for (GameTile tile : TileRegistry.getTiles()) {
            Map<Field, Object> fields = graphicFields(tile);
            if (!fields.isEmpty()) out.put(tile, fields);
        }
        Field icon = Reflect.field(Item.class, "itemTexture");
        for (Item item : ItemRegistry.getItems()) {
            if (item instanceof TileItem) out.put(item, Collections.singletonMap(icon, (Object) Reflect.get(Item.class, item, "itemTexture")));
        }
        return out;
    }

    /** The owner's own non-final fields that hold a texture or an atlas piece (directly or inside), with their values. */
    private static Map<Field, Object> graphicFields(Object owner) {
        Map<Field, Object> out = new HashMap<>();
        for (Field field : TextureRefs.instanceFields(owner.getClass())) {
            if (Modifier.isFinal(field.getModifiers())) continue;
            try {
                Object value = field.get(owner);
                if (value != null && TextureRefs.holdsGraphics(value)) out.put(field, value);
            } catch (Throwable ignored) {
                // Not ours to keep
            }
        }
        return out;
    }

    private static void restore(Map<Object, Map<Field, Object>> state) {
        for (Map.Entry<Object, Map<Field, Object>> e : state.entrySet()) setFields(e.getKey(), e.getValue());
    }

    private static void setFields(Object owner, Map<Field, Object> fields) {
        for (Map.Entry<Field, Object> f : fields.entrySet()) {
            try {
                f.getKey().set(owner, f.getValue());
            } catch (Throwable ignored) {
                // A field that can't be set keeps its value
            }
        }
    }

    // ===== Developer check (VisualSelfTest) =====

    /**
     * Test only: after a switch to a kept variant, builds everything again the slow way and compares it, pixel by
     * pixel, with what the switch put back. Returns a summary; the kept variant is put back afterwards.
     */
    static String verifyKept(int variant) {
        Map<Object, Map<Field, Object>> objects = objectStates.get(variant);
        Map<Object, Map<Field, Object>> tiles = tileStates.get(variant);
        Integer atlasId = tileAtlasIds.get(variant);
        if (objects == null && (tiles == null || atlasId == null)) return null;
        reloading = true;
        try {
            StringBuilder out = new StringBuilder();
            if (objects != null) {
                int compared = 0;
                List<String> different = new ArrayList<>();
                Set<GameTexture> keep = keepSet();
                Map<?, ?> damaged = Reflect.get(ObjectDamagedTextureArray.class, null, "loadedTextures");
                damaged.clear();
                for (Object owner : objects.keySet()) {
                    if (!(owner instanceof GameObject)) continue;
                    GameObject object = (GameObject) owner;
                    List<GameTexture> kept = TextureRefs.ordered(object);
                    Map<Field, Object> oldSections = sectionFields(object);
                    object.loadTextures();
                    restorePlaceholders(object, oldSections);
                    List<GameTexture> fresh = TextureRefs.ordered(object);
                    compared++;
                    if (!samePixels(kept, fresh)) different.add(object.getStringID());
                    setFields(object, objects.get(owner));
                    for (GameTexture t : fresh) {
                        if (!containsSame(kept, t) && !keep.contains(t)) retire(t);
                    }
                }
                out.append("objetos guardados x refeitos: ").append(compared).append(" comparados, ").append(different.size())
                        .append(" diferentes").append(different.isEmpty() ? "" : " " + different.subList(0, Math.min(10, different.size())));
            }
            if (tiles != null && atlasId != null) {
                GameTexture atlas = GameTile.generatedTileTexture;
                ByteBuffer kept = read(atlasId, atlas.getWidth(), atlas.getHeight());
                Built built = buildTiles();
                int freshId = built.atlas.getTextureID();
                ByteBuffer fresh = read(freshId, atlas.getWidth(), atlas.getHeight());
                boolean same = built.atlas.getWidth() == atlas.getWidth() && built.atlas.getHeight() == atlas.getHeight() && kept.equals(fresh);
                for (GameTextureSection section : built.sections) Reflect.set(GameTextureSection.class, section, "texture", atlas);
                restore(tiles);
                built.atlas.delete();
                Set<GameTexture> keep = keepSet();
                for (GameTexture texture : built.added) {
                    if (texture != null && !keep.contains(texture)) retire(texture);
                }
                if (out.length() > 0) out.append("; ");
                out.append("atlas dos pisos guardado x refeito: ").append(same ? "igual" : "DIFERENTE");
            }
            return out.toString();
        } finally {
            reloading = false;
        }
    }

    private static boolean containsSame(List<GameTexture> list, GameTexture texture) {
        for (GameTexture t : list) {
            if (t == texture) return true;
        }
        return false;
    }

    /** Test only: video memory the kept variants hold, in MB (objects, their icons and the tile atlases). */
    static String keptMemory() {
        Set<GameTexture> textures = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
        for (Map<Object, Map<Field, Object>> state : objectStates.values()) {
            for (Map<Field, Object> fields : state.values()) {
                for (Object value : fields.values()) textures.addAll(TextureRefs.inside(value));
            }
        }
        textures.removeAll(keepSet());
        long bytes = 0;
        for (GameTexture t : textures) bytes += 4L * t.getWidth() * t.getHeight();
        GameTexture atlas = GameTile.generatedTileTexture;
        long atlasBytes = atlas == null ? 0 : 4L * atlas.getWidth() * atlas.getHeight() * tileAtlasIds.size();
        return textures.size() + " texturas de objetos (" + bytes / 1048576 + " MB) e " + tileAtlasIds.size() + " atlas de pisos ("
                + atlasBytes / 1048576 + " MB)";
    }

    private static ByteBuffer read(int textureId, int width, int height) {
        ByteBuffer buffer = org.lwjgl.BufferUtils.createByteBuffer(width * height * 4);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        return buffer;
    }

    private static boolean samePixels(List<GameTexture> a, List<GameTexture> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            GameTexture x = a.get(i);
            GameTexture y = b.get(i);
            if (x == y) continue;
            if (x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) return false;
            ByteBuffer px = read(x.getTextureID(), x.getWidth(), x.getHeight());
            ByteBuffer py = read(y.getTextureID(), y.getWidth(), y.getHeight());
            if (!px.equals(py)) return false;
        }
        return true;
    }

    /** The object's own fields that hold an atlas piece, and their values. */
    private static Map<Field, Object> sectionFields(Object object) {
        return fieldsOfType(object, GameTextureSection.class);
    }

    /** The object's own fields of a type, and their values. */
    private static Map<Field, Object> fieldsOfType(Object object, Class<?> type) {
        Map<Field, Object> out = new HashMap<>();
        for (Field field : TextureRefs.instanceFields(object.getClass())) {
            if (!type.isAssignableFrom(field.getType())) continue;
            try {
                out.put(field, field.get(object));
            } catch (Throwable ignored) {
                // Not ours to fix
            }
        }
        return out;
    }

    /** A field that got a stand-in piece (a texture the atlas never had) gets its old piece back. */
    private static void restorePlaceholders(Object object, Map<Field, Object> oldSections) {
        for (Map.Entry<Field, Object> e : oldSections.entrySet()) {
            try {
                Object now = e.getKey().get(object);
                if (now != null && placeholders.contains(now)) e.getKey().set(object, e.getValue());
            } catch (Throwable ignored) {
                // Final fields are never stand-ins
            }
        }
    }

    private static boolean ownedBy(GameObject object, Set<String> classes) {
        for (Class<?> c = object.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            if (classes.contains(c.getName())) return true;
        }
        return false;
    }

    /**
     * The skin pictures are the loaded files themselves, recolored in place by GameSkin.loadTexture. Normally
     * VisualLook already gave them their recolored pixels; this is the fallback for a part it couldn't build: the
     * rotation just put the raw file into it, so only those listed are recolored (recoloring twice would ruin a part).
     */
    private static void reloadSkin(List<String> parts) {
        try {
            Method load = GameSkin.class.getDeclaredMethod("loadTexture", String.class);
            load.setAccessible(true);
            for (String part : parts) {
                GameTexture texture = (GameTexture) load.invoke(null, part);
                // The recolor works on the pixels in memory: upload them again
                if (texture != null && !texture.isFinal()) {
                    texture.resetTexture();
                    texture.makeFinal();
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void reloadHair() {
        Set<GameTexture> before = TextureRefs.ofStatics(GameHair.class);
        GameHair.loadHairTextures();
        retireReplaced(before, TextureRefs.ofStatics(GameHair.class), keepSet());
    }

    private static void reloadEyes() {
        Set<GameTexture> before = TextureRefs.ofStatics(GameEyes.class);
        GameEyes.loadEyeTextures();
        retireReplaced(before, TextureRefs.ofStatics(GameEyes.class), keepSet());
    }

    private static void reloadAchievements() {
        AchievementManager manager = GlobalData.achievements();
        if (manager == null) return;
        Set<GameTexture> before = TextureRefs.of(manager);
        manager.loadTextures();
        retireReplaced(before, TextureRefs.of(manager), keepSet());
    }

    /** Loads an item's icon again. The old one is kept: it belongs to the variant it was built for. */
    private static void reloadItemTexture(Item item) {
        try {
            Method load = Item.class.getDeclaredMethod("loadItemTextures");
            load.setAccessible(true);
            load.invoke(item);
        } catch (Throwable t) {
            SRS.warn("Visual rotation could not rebuild the icon of " + item.getStringID() + ": " + t);
        }
    }

    private static void invokeStatic(Class<?> owner, String name) {
        try {
            Method method = owner.getDeclaredMethod(name);
            method.setAccessible(true);
            method.invoke(null);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ===== Retiring replaced textures =====

    /** Textures that must never be retired: the loaded files (shared by everything) and the error texture. */
    static Set<GameTexture> keepSet() {
        Set<GameTexture> keep = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
        Map<String, GameTexture> loaded = Reflect.get(GameTexture.class, null, "loadedTextures");
        keep.addAll(loaded.values());
        keep.addAll(VisualRandomizer.heldTextures());
        if (GameResources.error != null) keep.add(GameResources.error);
        if (GameTile.generatedTileTexture != null) keep.add(GameTile.generatedTileTexture);
        return keep;
    }

    private static void retireReplaced(Set<GameTexture> before, Set<GameTexture> after, Set<GameTexture> keep) {
        for (GameTexture texture : before) {
            if (!after.contains(texture) && !keep.contains(texture)) retire(texture);
        }
    }

    /**
     * Frees a texture's GPU memory without breaking anything that may still draw it: its pixels come back to memory
     * first, so a later draw uploads it again instead of failing. Unused, it's garbage collected with its pixels.
     */
    static void retire(GameTexture texture) {
        try {
            if (texture.isFinal()) texture.restoreFinal();
            if (texture.buffer == null) return;
            texture.delete();
        } catch (Throwable t) {
            // Never worth stopping the rotation for
        }
    }

    /** Finds the textures an object holds, through its fields, arrays, collections and small helper objects. */
    static final class TextureRefs {

        private static final int MAX_DEPTH = 4;
        private static final Map<Class<?>, List<Field>> fields = new HashMap<>();

        private TextureRefs() {
        }

        static Set<GameTexture> of(Object root) {
            Set<GameTexture> out = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
            seen.add(root);
            visitFields(root, out, seen, 0);
            return out;
        }

        /** The textures an object holds, in field order (arrays in index order), each once. */
        static List<GameTexture> ordered(Object root) {
            // By identity: GameTexture.hashCode reads the pixels (from the GPU when the texture is final)
            final List<GameTexture> order = new ArrayList<>();
            Set<GameTexture> out = new java.util.AbstractSet<GameTexture>() {
                private final Set<GameTexture> seen = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());

                @Override
                public boolean add(GameTexture t) {
                    if (!seen.add(t)) return false;
                    order.add(t);
                    return true;
                }

                @Override
                public java.util.Iterator<GameTexture> iterator() {
                    return order.iterator();
                }

                @Override
                public int size() {
                    return order.size();
                }
            };
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
            seen.add(root);
            visitFields(root, out, seen, 0);
            return order;
        }

        /** The textures inside a value (a field value, an array...). */
        static Set<GameTexture> inside(Object value) {
            Set<GameTexture> out = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
            visit(value, out, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()), 0);
            return out;
        }

        /** Whether a field value holds a texture or an atlas piece, directly or inside. */
        static boolean holdsGraphics(Object value) {
            return holds(value, Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()), 0);
        }

        private static boolean holds(Object value, Set<Object> seen, int depth) {
            if (value == null || depth > MAX_DEPTH) return false;
            if (value instanceof GameTexture || value instanceof GameTextureSection) return true;
            if (value instanceof GameObject || value instanceof GameTile || value instanceof Item || value instanceof Enum
                    || value instanceof String || value instanceof Number || value instanceof Class || !seen.add(value)) {
                return false;
            }
            Class<?> type = value.getClass();
            if (type.isArray()) {
                if (type.getComponentType().isPrimitive()) return false;
                int length = Array.getLength(value);
                for (int i = 0; i < length; i++) {
                    if (holds(Array.get(value, i), seen, depth + 1)) return true;
                }
            } else if (value instanceof Collection) {
                int i = 0;
                for (Object element : (Collection<?>) value) {
                    if (i++ > 10000) break;
                    if (holds(element, seen, depth + 1)) return true;
                }
            } else if (value instanceof Map) {
                int i = 0;
                for (Object element : ((Map<?, ?>) value).values()) {
                    if (i++ > 10000) break;
                    if (holds(element, seen, depth + 1)) return true;
                }
            } else if (type.getName().startsWith("necesse.")) {
                for (Field field : instanceFields(type)) {
                    try {
                        if (holds(field.get(value), seen, depth + 1)) return true;
                    } catch (Throwable ignored) {
                        // Same as visitFields
                    }
                }
            }
            return false;
        }

        static Set<GameTexture> ofStatics(Class<?> owner) {
            Set<GameTexture> out = Collections.newSetFromMap(new IdentityHashMap<GameTexture, Boolean>());
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
            for (Field field : owner.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                try {
                    field.setAccessible(true);
                    visit(field.get(null), out, seen, 0);
                } catch (Throwable ignored) {
                    // A field we can't read holds nothing we rebuild
                }
            }
            return out;
        }

        private static void visit(Object value, Set<GameTexture> out, Set<Object> seen, int depth) {
            if (value == null || depth > MAX_DEPTH) return;
            if (value instanceof GameTexture) {
                out.add((GameTexture) value);
                return;
            }
            // Atlas pieces point at the atlas, which is never retired here; registry entries are their own roots
            if (value instanceof GameTextureSection || value instanceof GameObject || value instanceof GameTile || value instanceof Item
                    || value instanceof Enum || value instanceof String || value instanceof Number || value instanceof Class) {
                return;
            }
            if (!seen.add(value)) return;
            Class<?> type = value.getClass();
            if (type.isArray()) {
                if (type.getComponentType().isPrimitive()) return;
                int length = Array.getLength(value);
                for (int i = 0; i < length; i++) visit(Array.get(value, i), out, seen, depth + 1);
            } else if (value instanceof Collection) {
                int i = 0;
                for (Object element : (Collection<?>) value) {
                    if (i++ > 10000) break;
                    visit(element, out, seen, depth + 1);
                }
            } else if (value instanceof Map) {
                int i = 0;
                for (Object element : ((Map<?, ?>) value).values()) {
                    if (i++ > 10000) break;
                    visit(element, out, seen, depth + 1);
                }
            } else if (type.getName().startsWith("necesse.")) {
                visitFields(value, out, seen, depth + 1);
            }
        }

        private static void visitFields(Object target, Set<GameTexture> out, Set<Object> seen, int depth) {
            for (Field field : instanceFields(target.getClass())) {
                try {
                    visit(field.get(target), out, seen, depth);
                } catch (Throwable ignored) {
                    // Same as above
                }
            }
        }

        static synchronized List<Field> instanceFields(Class<?> type) {
            List<Field> list = fields.get(type);
            if (list == null) {
                list = new ArrayList<>();
                for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                    for (Field field : c.getDeclaredFields()) {
                        if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                        try {
                            field.setAccessible(true);
                            list.add(field);
                        } catch (Throwable ignored) {
                            // Fields of classes outside the game can't be opened; they hold no textures
                        }
                    }
                }
                fields.put(type, list);
            }
            return list;
        }
    }

}
