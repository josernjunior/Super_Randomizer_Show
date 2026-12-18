package srs.random;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import necesse.engine.GlobalData;
import necesse.engine.achievements.Achievement;
import necesse.engine.achievements.AchievementManager;
import necesse.gfx.GameEyes;
import necesse.gfx.GameHair;
import necesse.gfx.GameSkin;
import necesse.gfx.GameSkinColors;
import necesse.gfx.gameTexture.GameTexture;
import necesse.gfx.gameTexture.MergeFunction;
import necesse.gfx.res.ResourceEncoder;
import srs.core.Reflect;
import srs.core.SRS;

/**
 * Feature 13c for the player's hair, face features and eyes. The game builds them from the loaded pictures with a
 * recolor and an edge pass that create a Color object per pixel ({@code GameSkinColors.replaceIndexColors},
 * {@code GameTexture.runPreAntialias}): rebuilding all of them on the render thread took about a second at every
 * rotation switch. Here they are built on the rotation's background thread, from the new pictures it just decoded,
 * as plain in-memory textures (no GPU call), and only those whose own picture changed. The render thread then only
 * puts them in place and uploads them.
 * <p>
 * The steps copy the game's own (GameHair.loadFrontTexture, loadBackTexture, loadWigTexture, GameEyes.loadTextures)
 * minus their makeFinal, which needs the GPU. A picture this class doesn't know falls back to
 * {@link VisualReload}'s full rebuild.
 */
final class VisualLook {

    private static final Pattern HAIR = Pattern.compile("^player/(hair|facialfeature)/(hair|facialfeature)(\\d+)(_back)?\\.png$");
    private static final Pattern WIGS = Pattern.compile("^player/(hair|facialfeature)/wigs\\.png$");
    private static final Pattern EYES = Pattern.compile("^player/eyes/eyes(\\d+)?(_closed)?\\.png$");
    private static final Pattern SKIN = Pattern.compile("^player/skin/([a-z_]+)\\.png$");
    private static final Pattern ACHIEVEMENT = Pattern.compile("^achievements/(.+)_(complete|incomplete)\\.png$");
    /** The achievement frame and its mask (never swapped), decoded once on the background thread. */
    private static GameTexture achievementBorder;
    private static GameTexture achievementMask;

    /** One texture to put in a field: an instance field of owner, or a static field of type when owner is null. */
    private static final class Change {
        final Class<?> type;
        final Object owner;
        final String field;
        final GameTexture texture;

        Change(Class<?> type, Object owner, String field, GameTexture texture) {
            this.type = type;
            this.owner = owner;
            this.field = field;
            this.texture = texture;
        }
    }

    /** What the background thread built, for {@link #apply}. */
    static final class Prebuilt {
        final List<Change> changes = new ArrayList<>();
        /** Requested paths whose built textures are all here, so the full rebuild can skip them. */
        final Set<String> handled = new HashSet<>();
        /** The default closed eyes, when eyes_closed changed: eyes using the old ones get the new ones. */
        GameTexture[] oldDefaultClosed;
        GameTexture[] newDefaultClosed;
        /** Requested path -> the pixels its texture must get instead of the file's (the recolored skin). */
        final Map<String, ByteBuffer> pixels = new java.util.HashMap<>();
    }

    private VisualLook() {
    }

    /**
     * Background thread. Pictures: requested path -> its new pixels (RGBA, width x height). Never throws: a picture
     * that fails is left to the full rebuild.
     */
    static Prebuilt prebuild(Map<String, Picture> pictures) {
        Prebuilt out = new Prebuilt();
        for (Map.Entry<String, Picture> e : pictures.entrySet()) {
            String key = e.getKey();
            try {
                if (buildHair(key, e.getValue(), out) || buildWigs(key, e.getValue(), out) || buildEyes(key, e.getValue(), out)
                        || buildSkin(key, e.getValue(), out) || buildAchievement(key, e.getValue(), out)) {
                    out.handled.add(key);
                }
            } catch (Throwable t) {
                SRS.warn("Visual rotation could not prepare " + key + ", it is rebuilt the slow way: " + t);
            }
        }
        return out;
    }

    private static boolean buildHair(String key, Picture picture, Prebuilt out) {
        Matcher m = HAIR.matcher(key);
        if (!m.matches() || !m.group(1).equals(m.group(2))) return false;
        boolean facial = m.group(1).equals("facialfeature");
        int index = Integer.parseInt(m.group(3));
        boolean back = m.group(4) != null;
        if (index == 0) return true;
        for (GameHair hair : hairs(facial)) {
            if (hair.hairIndex != index) continue;
            GameTexture texture = new GameTexture(picture.texture());
            // The front is always recolored; the back only when the index is positive (GameHair.loadBackTexture)
            if (!back || index > 0) GameHair.colors.replaceIndexColors(texture, 1);
            texture.runPreAntialias(false);
            out.changes.add(new Change(GameHair.class, hair, back ? "backTexture" : "texture", texture));
        }
        return true;
    }

    private static boolean buildWigs(String key, Picture picture, Prebuilt out) {
        Matcher m = WIGS.matcher(key);
        if (!m.matches()) return false;
        GameTexture wigs = picture.texture();
        for (GameHair hair : hairs(m.group(1).equals("facialfeature"))) {
            // A sheet too small for this hair keeps its old wig (the game would use the error texture)
            if (wigs.getWidth() < 32 * (hair.hairIndex + 1)) continue;
            GameTexture texture = new GameTexture(new GameTexture(wigs, 32 * hair.hairIndex, 0, 32, 32));
            GameHair.colors.replaceIndexColors(texture, 1);
            texture.runPreAntialias(false);
            out.changes.add(new Change(GameHair.class, hair, "wigTexture", texture));
        }
        return true;
    }

    private static boolean buildEyes(String key, Picture picture, Prebuilt out) {
        Matcher m = EYES.matcher(key);
        if (!m.matches()) return false;
        boolean closed = m.group(2) != null;
        GameTexture[] built = eyeTextures(picture.texture());
        if (m.group(1) == null) {
            // eyes_closed: the default closed eyes, used by every eye without a closed picture of its own
            if (!closed) return false;
            out.oldDefaultClosed = new GameTexture[]{GameEyes.defaultClosedEyeTexture, GameEyes.defaultClosedSkinTexture};
            out.newDefaultClosed = built;
            out.changes.add(new Change(GameEyes.class, null, "defaultClosedEyeTexture", built[0]));
            out.changes.add(new Change(GameEyes.class, null, "defaultClosedSkinTexture", built[1]));
            return true;
        }
        int index = Integer.parseInt(m.group(1));
        for (GameEyes eye : eyes()) {
            if (eye.eyeIndex != index) continue;
            out.changes.add(new Change(GameEyes.class, eye, closed ? "closedEyeColorTexture" : "openEyeColorTexture", built[0]));
            out.changes.add(new Change(GameEyes.class, eye, closed ? "closedSkinColorTexture" : "openSkinColorTexture", built[1]));
        }
        return true;
    }

    /**
     * GameSkin.loadTexture recolors the loaded skin picture itself, in place. The rotation gives the texture the
     * recolored pixels straight away instead of the file's, so nothing is left to do on the render thread.
     */
    private static boolean buildSkin(String key, Picture picture, Prebuilt out) {
        Matcher m = SKIN.matcher(key);
        if (!m.matches() || m.group(1).equals("skincolors")) return false;
        GameTexture texture = new GameTexture(picture.texture());
        GameSkin.colors.replaceIndexColors(texture, 1);
        texture.runPreAntialias(false);
        out.pixels.put(key, texture.buffer);
        return true;
    }

    /** Achievement.borderTexture: the icon cut by the frame's mask, with the frame on top. */
    private static boolean buildAchievement(String key, Picture picture, Prebuilt out) throws java.io.IOException {
        Matcher m = ACHIEVEMENT.matcher(key);
        if (!m.matches()) return false;
        AchievementManager manager = GlobalData.achievements();
        if (manager == null) return false;
        if (achievementBorder == null) {
            achievementBorder = new GameTexture("srs-border", ResourceEncoder.getResourceBytes("achievements/border.png"));
            achievementMask = new GameTexture("srs-border-mask", ResourceEncoder.getResourceBytes("achievements/border_mask.png"));
        }
        boolean complete = m.group(2).equals("complete");
        List<Achievement> achievements = Reflect.get(AchievementManager.class, manager, "achievements");
        boolean found = false;
        for (Achievement achievement : achievements) {
            if (!achievement.stringID.equals(m.group(1))) continue;
            GameTexture texture = new GameTexture(picture.texture());
            texture.merge(achievementMask, 0, 0, MergeFunction.ALPHA_MASK);
            texture.merge(achievementBorder, 0, 0, MergeFunction.NORMAL);
            out.changes.add(new Change(Achievement.class, achievement, complete ? "completeTexture" : "incompleteTexture", texture));
            found = true;
        }
        return found;
    }

    /** GameEyes.loadTextures: the eye colors without the skin tones, and the skin tones without the eye colors. */
    private static GameTexture[] eyeTextures(GameTexture original) {
        return new GameTexture[]{eyeTexture(original, GameEyes.colors, GameSkin.colors), eyeTexture(original, GameSkin.colors, GameEyes.colors)};
    }

    private static GameTexture eyeTexture(GameTexture original, GameSkinColors colors, GameSkinColors removeTones) {
        GameTexture texture = new GameTexture(original);
        colors.removeToneColors(texture, removeTones.getToneColors(), new HashSet<>(colors.getToneColors()));
        colors.replaceIndexColors(texture, 1);
        texture.runPreAntialias(false);
        return texture;
    }

    private static List<GameHair> hairs(boolean facial) {
        return Reflect.get(GameHair.class, null, facial ? "facialFeatures" : "hairs");
    }

    private static List<GameEyes> eyes() {
        return Reflect.get(GameEyes.class, null, "eyes");
    }

    /**
     * Render thread: puts the built textures in place and uploads them. The textures they replace are retired, so a
     * rotation never leaks video memory.
     */
    static void apply(Prebuilt built) {
        if (built == null || built.changes.isEmpty()) return;
        long start = System.nanoTime();
        Set<GameTexture> keep = VisualReload.keepSet();
        List<GameTexture> replaced = new ArrayList<>();
        for (Change change : built.changes) {
            try {
                GameTexture old = Reflect.get(change.type, change.owner, change.field);
                change.texture.makeFinal();
                Reflect.set(change.type, change.owner, change.field, change.texture);
                if (old != null && old != change.texture) replaced.add(old);
            } catch (Throwable t) {
                SRS.warn("Visual rotation could not put " + change.field + " in place: " + t);
            }
        }
        // Eyes without a closed picture of their own hold the default closed eyes: they follow them
        if (built.oldDefaultClosed != null) {
            for (GameEyes eye : eyes()) {
                if (eye.closedEyeColorTexture == built.oldDefaultClosed[0]) eye.closedEyeColorTexture = built.newDefaultClosed[0];
                if (eye.closedSkinColorTexture == built.oldDefaultClosed[1]) eye.closedSkinColorTexture = built.newDefaultClosed[1];
            }
        }
        for (GameTexture old : replaced) {
            if (!keep.contains(old)) VisualReload.retire(old);
        }
        SRS.log("Visual rotation: put " + built.changes.size() + " hair, eye and achievement textures in place in " + (System.nanoTime() - start) / 1000000 + " ms");
    }

    /** New pixels of one requested path, decoded by the rotation's background thread. */
    static final class Picture {
        private final ByteBuffer pixels;
        private final int width;
        private final int height;
        private GameTexture texture;

        Picture(ByteBuffer pixels, int width, int height) {
            this.pixels = pixels;
            this.width = width;
            this.height = height;
        }

        /** The pixels as an in-memory texture (never final, so the game's texture code never asks the GPU for it). */
        GameTexture texture() {
            if (texture == null) texture = new GameTexture("srs-look", width, height, pixels.duplicate());
            return texture;
        }
    }

}
