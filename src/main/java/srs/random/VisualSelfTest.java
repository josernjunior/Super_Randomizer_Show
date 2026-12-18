package srs.random;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.nio.ByteBuffer;
import necesse.engine.GlobalData;
import necesse.engine.achievements.Achievement;
import necesse.engine.achievements.AchievementManager;
import necesse.engine.network.client.Client;
import necesse.engine.registries.ObjectRegistry;
import necesse.engine.registries.TileRegistry;
import necesse.gfx.HumanGender;
import necesse.gfx.GameEyes;
import necesse.gfx.GameHair;
import necesse.gfx.GameSkin;
import necesse.gfx.Renderer;
import necesse.gfx.gameTexture.GameTexture;
import necesse.gfx.gameTexture.GameTextureSection;
import necesse.inventory.item.Item;
import necesse.level.gameObject.GameObject;
import necesse.level.gameTile.GameTile;
import srs.core.SRS;

/**
 * Developer test of the visual rotation in the real client, off unless the JVM is started with
 * {@code -Dsrs.visualTest=<seconds>}: the rotation then switches every that many seconds instead of every 6 minutes
 * of play, and after each switch every atlas piece the objects and tiles hold is checked (a piece that was never
 * generated has no texture and is 0 wide, which crashes the game the moment it's drawn or divided by) and a
 * screenshot is taken. Results go to the log with the prefix "[SRS-TEST]".
 */
public final class VisualSelfTest {

    private static final String PROPERTY = "srs.visualTest";
    private static boolean baseline;
    private static long screenshotAt;

    private VisualSelfTest() {
    }

    public static boolean enabled() {
        return System.getProperty(PROPERTY) != null;
    }

    /** Milliseconds per rotation variant in test mode. */
    public static long period() {
        try {
            return Math.max(2000L, (long) (Double.parseDouble(System.getProperty(PROPERTY)) * 1000));
        } catch (Exception e) {
            return 20000L;
        }
    }

    /** Called every client frame from the rotation tick. */
    static void tick(Client client) {
        if (!enabled() || client == null || client.worldEntity == null) return;
        if (!baseline) {
            baseline = true;
            check("ao entrar");
            screenshotAt = System.currentTimeMillis() + 3000;
        }
        if (screenshotAt > 0 && System.currentTimeMillis() >= screenshotAt) {
            screenshotAt = 0;
            try {
                Renderer.takeScreenshot(null);
                SRS.log("[SRS-TEST] screenshot");
            } catch (Throwable t) {
                SRS.warn("[SRS-TEST] screenshot failed: " + t);
            }
        }
    }

    /** Called after a rotation switch was applied and rebuilt. */
    static void afterSwitch(int variant) {
        if (!enabled()) return;
        check("opcao " + (variant + 1));
        compareLook("opcao " + (variant + 1));
        String kept = VisualReload.verifyKept(variant);
        if (kept != null) SRS.log("[SRS-TEST] opcao " + (variant + 1) + ": " + kept + "; guardado: " + VisualReload.keptMemory());
        screenshotAt = System.currentTimeMillis() + 3000;
    }

    /**
     * The hair and eyes VisualLook built on the background thread must be exactly what the game's own loaders build
     * from the same pictures: each is built again the game's way and compared pixel by pixel.
     */
    private static void compareLook(String when) {
        int compared = 0;
        int different = 0;
        List<String> examples = new ArrayList<>();
        try {
            for (boolean facial : new boolean[]{false, true}) {
                String folder = facial ? "facialfeature" : "hair";
                List<GameHair> hairs = srs.core.Reflect.get(GameHair.class, null, facial ? "facialFeatures" : "hairs");
                for (GameHair hair : hairs) {
                    if (hair.hairIndex == 0) continue;
                    GameHair fresh = new GameHair(hair.hairIndex, 0, HumanGender.NEUTRAL, facial);
                    fresh.loadFrontTexture(folder, folder);
                    fresh.loadBackTexture(folder, folder);
                    fresh.loadWigTexture(folder);
                    for (String field : new String[]{"texture", "backTexture", "wigTexture"}) {
                        GameTexture a = srs.core.Reflect.get(GameHair.class, hair, field);
                        GameTexture b = srs.core.Reflect.get(GameHair.class, fresh, field);
                        if (a == null && b == null) continue;
                        compared++;
                        if (!samePixels(a, b)) {
                            different++;
                            if (examples.size() < 8) examples.add(folder + hair.hairIndex + "." + field);
                        }
                        if (b != null && b != a) b.delete();
                    }
                }
            }
            java.lang.reflect.Method load = GameEyes.class.getDeclaredMethod("loadTextures", GameTexture.class);
            load.setAccessible(true);
            List<GameEyes> eyes = srs.core.Reflect.get(GameEyes.class, null, "eyes");
            for (GameEyes eye : eyes) {
                GameTexture original = GameTexture.fromFile("player/eyes/eyes" + eye.eyeIndex, true);
                GameTexture[] fresh = (GameTexture[]) load.invoke(null, original);
                GameTexture[] mine = {eye.openEyeColorTexture, eye.openSkinColorTexture};
                for (int i = 0; i < 2; i++) {
                    compared++;
                    if (!samePixels(mine[i], fresh[i])) {
                        different++;
                        if (examples.size() < 8) examples.add("eyes" + eye.eyeIndex + (i == 0 ? ".eye" : ".skin"));
                    }
                    fresh[i].delete();
                }
            }
            // Achievements: Achievement.borderTexture from the loaded icon, against what VisualLook put in place
            java.lang.reflect.Method border = Achievement.class.getDeclaredMethod("borderTexture", String.class);
            border.setAccessible(true);
            List<Achievement> achievements = srs.core.Reflect.get(AchievementManager.class, GlobalData.achievements(), "achievements");
            for (Achievement achievement : achievements) {
                for (String state : new String[]{"complete", "incomplete"}) {
                    GameTexture fresh = (GameTexture) border.invoke(achievement, achievement.stringID + "_" + state);
                    GameTexture mine = srs.core.Reflect.get(Achievement.class, achievement, state + "Texture");
                    compared++;
                    if (!samePixels(mine, fresh)) {
                        different++;
                        if (examples.size() < 8) examples.add(achievement.stringID + "_" + state);
                    }
                    if (fresh != mine) fresh.delete();
                }
            }
            // Skin: the raw picture put back and recolored by GameSkin.loadTexture itself, against what is shown
            java.lang.reflect.Method skin = GameSkin.class.getDeclaredMethod("loadTexture", String.class);
            skin.setAccessible(true);
            for (String part : new String[]{"head", "body", "arms_left", "arms_right", "feet"}) {
                String key = "player/skin/" + part + ".png";
                GameTexture texture = GameTexture.fromFile("player/skin/" + part, true);
                ByteBuffer raw = VisualRandomizer.shownPixels(key, texture.getWidth(), texture.getHeight());
                if (raw == null) continue;
                texture.ensureNotFinal();
                ByteBuffer mine = org.lwjgl.BufferUtils.createByteBuffer(texture.buffer.capacity());
                for (int i = 0; i < mine.capacity(); i++) mine.put(i, texture.buffer.get(i));
                VisualRandomizer.setPixels(texture, raw);
                skin.invoke(null, part);
                texture.ensureNotFinal();
                boolean same = true;
                for (int i = 0; i < mine.capacity() && same; i++) same = mine.get(i) == texture.buffer.get(i);
                compared++;
                if (!same) {
                    different++;
                    if (examples.size() < 8) examples.add("skin " + part);
                }
                VisualRandomizer.setPixels(texture, mine);
                texture.makeFinal();
            }
        } catch (Throwable t) {
            SRS.warn("[SRS-TEST] comparacao de cabelo, olhos, pele e conquistas falhou: " + t);
            return;
        }
        SRS.log("[SRS-TEST] " + when + ": cabelo, olhos, pele e conquistas montados em segundo plano x montados pelo jogo: " + compared + " comparados, "
                + different + " diferentes" + (examples.isEmpty() ? "" : " " + examples));
    }

    private static boolean samePixels(GameTexture a, GameTexture b) {
        if (a == null || b == null) return a == b;
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        boolean aFinal = a.isFinal();
        boolean bFinal = b.isFinal();
        a.ensureNotFinal();
        b.ensureNotFinal();
        boolean same = true;
        for (int i = 0; i < a.getWidth() * a.getHeight() * 4; i++) {
            if (a.buffer.get(i) != b.buffer.get(i)) {
                same = false;
                break;
            }
        }
        if (aFinal) a.makeFinal();
        if (bFinal) b.makeFinal();
        return same;
    }

    private static void check(String when) {
        int checked = 0;
        List<String> bad = new ArrayList<>();
        for (GameObject object : ObjectRegistry.getObjects()) {
            for (Map.Entry<String, GameTextureSection> e : sections(object).entrySet()) {
                checked++;
                if (!valid(e.getValue())) bad.add(object.getStringID() + "." + e.getKey());
            }
        }
        for (GameTile tile : TileRegistry.getTiles()) {
            for (Map.Entry<String, GameTextureSection> e : sections(tile).entrySet()) {
                checked++;
                if (!valid(e.getValue())) bad.add("tile " + tile.getStringID() + "." + e.getKey());
            }
        }
        int badTextures = 0;
        for (GameTexture texture : VisualRandomizer.heldTextures()) {
            if (texture.getWidth() <= 0 || texture.getHeight() <= 0) badTextures++;
        }
        SRS.log("[SRS-TEST] " + when + " (modo " + VisualRandomizer.mode() + "): " + checked + " pecas de atlas, " + bad.size() + " ruins"
                + (bad.isEmpty() ? "" : " " + bad.subList(0, Math.min(15, bad.size()))) + "; " + VisualRandomizer.heldTextures().size()
                + " texturas seguidas, " + badTextures + " sem tamanho");
    }

    private static boolean valid(GameTextureSection section) {
        return section.getTexture() != null && section.getWidth() > 0 && section.getHeight() > 0;
    }

    /** Atlas pieces reachable from an object, through its fields, arrays, collections and lambdas. */
    private static Map<String, GameTextureSection> sections(Object root) {
        Map<String, GameTextureSection> out = new java.util.LinkedHashMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        seen.add(root);
        visitFields(root, "", out, seen, 0);
        return out;
    }

    private static void visitFields(Object target, String path, Map<String, GameTextureSection> out, Set<Object> seen, int depth) {
        for (Field field : VisualReload.TextureRefs.instanceFields(target.getClass())) {
            try {
                visit(field.get(target), path + field.getName(), out, seen, depth);
            } catch (Throwable ignored) {
                // Unreadable: nothing to check
            }
        }
    }

    private static void visit(Object value, String path, Map<String, GameTextureSection> out, Set<Object> seen, int depth) {
        if (value == null || depth > 4) return;
        if (value instanceof GameTextureSection) {
            out.put(path, (GameTextureSection) value);
            return;
        }
        if (value instanceof GameTexture || value instanceof GameObject || value instanceof GameTile || value instanceof Item
                || value instanceof Enum || value instanceof String || value instanceof Number || value instanceof Class) {
            return;
        }
        if (!seen.add(value)) return;
        Class<?> type = value.getClass();
        if (type.isArray()) {
            if (type.getComponentType().isPrimitive()) return;
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) visit(Array.get(value, i), path + "[" + i + "]", out, seen, depth + 1);
        } else if (value instanceof Collection) {
            int i = 0;
            for (Object element : (Collection<?>) value) {
                if (i > 2000) break;
                visit(element, path + "[" + i++ + "]", out, seen, depth + 1);
            }
        } else if (value instanceof Map) {
            int i = 0;
            for (Object element : ((Map<?, ?>) value).values()) {
                if (i > 2000) break;
                visit(element, path + "{" + i++ + "}", out, seen, depth + 1);
            }
        } else if (type.getName().startsWith("necesse.")) {
            visitFields(value, path + ".", out, seen, depth + 1);
        }
    }

}
