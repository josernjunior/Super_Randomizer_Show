package srs.random;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import necesse.engine.registries.ObjectRegistry;
import necesse.level.gameObject.GameObject;
import necesse.level.gameObject.SeedObject;
import srs.core.Reflect;

/**
 * Feature 13d: the texture groups of the visual randomizer (trees, walls, tiles...). Each texture file belongs to at most
 * one group, worked out from its folder and file name. In the mode "groups" it only swaps with files of its own group
 * (and only with files of the same size); in the modes "any" and "anyresize" with any chosen texture.
 */
public final class VisualGroups {

    /** Every group key, in the order of the settings screen. */
    public static final String[] KEYS = {"trees", "plants", "rocks", "walls", "furniture", "lights", "stations", "decor", "traps",
            "terrain", "floors", "liquids", "particles", "icons", "look"};

    /**
     * Parts of a family in these groups: the old parts plus the states objects and icons come in (an open chest, an
     * unlit lamp, a finished achievement), so those always swap together with their object.
     */
    public static final Pattern PART = Pattern.compile("^(.+?)(_?arms_left|_?arms_right|_shadow|_front|_back|_glow|_mask|_left|_right|_top|_bottom"
            + "|_head|_body|_feet|_light|_lights|_open|_off|_on|_base|_closed|_complete|_incomplete)$");

    /** Masks, overlays and color tables: the game uses them to build other pictures, so they never swap. */
    private static final Set<String> TECHNICAL = new HashSet<>(Arrays.asList(
            "objects/oremask", "objects/breakobjectoverlay", "objects/fertilizer", "objects/pressureplatemask", "objects/pressureplatemaskdark",
            "objects/pressureplatemasklight", "tiles/itemmask", "tiles/shoremask", "tiles/splattingmask", "tiles/splattingmaskwide",
            "tiles/breaktileoverlay", "tiles/liquidcolors", "tiles/bucket", "achievements/border", "achievements/border_mask",
            "incursionperks/lockedperkoverlay", "player/eyes/eyecolors", "player/skin/skincolors", "player/hair/haircolors", "buffs/unknown",
            "buffs/mask", "items/oremask", "mobs/boatmask", "mobs/runeboundboatmask", "mobs/mountmask", "mobs/swimmask"));

    /**
     * Masks, overlays and color tables never swap, in any folder or group (the hair colors are in the hair folder).
     * Masks are solid white shapes the game cuts other pictures with: a helmet's hair mask (player/armor/X_hairmask),
     * the swimming and riding masks. Drawn as a picture, one is a solid block of color (the default shoes taking a hair
     * mask drew one behind the player), and a picture used as a mask cuts the wrong shape. A family's own mask (X_mask:
     * a bed's, a mount's, a burrowing boss's) is a part ({@link #PART}): it travels with its family, and in the modes
     * any/anyresize it only ever takes another family's mask.
     */
    public static boolean isTechnical(String folder, String name) {
        return TECHNICAL.contains(folder + "/" + name) || name.endsWith("_hairmask");
    }

    private static final Pattern TREES = Pattern.compile(".*(tree|treestump|treestumproots|sapling)$|^bonsaitree\\d*$|^deadwood$");
    private static final Pattern WALLS = Pattern.compile(".*(wall|fence|fencegate|hedge|hedgegate|column)$");
    private static final Pattern ROCKS = Pattern.compile(".*(rock|rocksmall|rocks|ore|cluster|cluster_small|clusterpure)$|^cryptorerock.*|^runicboulder$|^smallrunestone$");
    private static final Pattern PLANTS = Pattern.compile(".*(bush|grass|flowerpatch|mushroom|reeds|cattail|sunflower|iceblossom|firemone|caveglow|thorns"
            + "|leafpile|swamproot|swampspore|glowcoral|cactus|dryadplant|ancientroots|experimentalroot)$");
    private static final Pattern TRAPS = Pattern.compile(".*trap.*|^minecarttrack.*|^(rocklever|ladderdown|ladderup|deepladderdown|deepladderup"
            + "|dungeonentrance|dungeonexit|templeentrance|templeexit|trialentrance|trialexit|tnt|explosivebarrel|electrictower|ledpanel|waystone"
            + "|teleportationstone|homestone|fallingicespikes)$");
    private static final Pattern STATIONS = Pattern.compile(".*(workstation|workstationduo|anvil|carpentersbench|alchemytable|forge|cookingstation"
            + "|landscapingstation|upgradestation|salvagestation|transmutationstation|cheesepress|grainmill|grainmillblade|compostbin|apiary"
            + "|cartographertable|coolingbox|feedingtrough|stewpot|campfire_pot|campfire_roaster|musicplayer|beehive|shippingchest|fireworkdispenser"
            + "|cuttingboard|coolingtower|witchcauldron|armorstand|missionboard|trainingdummy)$|^incinerator.*");
    private static final Pattern LIGHTS = Pattern.compile(".*(torch|lamp|lantern|candle|candles|candleset|candelabra|candlestand|candlestandduo"
            + "|candlepedestal|brazier|chalice|fireflyjar)$|^campfire$");
    private static final Pattern FURNITURE = Pattern.compile(".*(chest|storagebox|chair|bench|table|diningset|bed|bookshelf|shelf|cabinet|dresser"
            + "|desk|display|bathtub|toilet|sink|stool|clock|carpet|rug|throne)$");

    /**
     * Groups whose folders never mix: the player's eyes, face features and skin are drawn by different code (eyes
     * recolored over the face), so an eye sheet only swaps with eye sheets, never with a head of the same size.
     */
    public static boolean perFolder(String group) {
        return group.equals("look");
    }

    /** Texture names of every crop growth stage (SeedObject), read from the object registry. */
    private static Set<String> crops;

    private VisualGroups() {
    }

    /**
     * The group of a texture, or null when it isn't in any.
     *
     * @param folder the folder ("objects", "tiles", "player/eyes"...)
     * @param base   the file name without extension and without its part suffix
     */
    public static String groupOf(String folder, String base) {
        if (TECHNICAL.contains(folder + "/" + base)) return null;
        if (folder.equals("objects")) return objectGroup(base);
        if (folder.equals("objects/carpets")) return base.endsWith("mask") ? null : "furniture";
        if (folder.startsWith("objects/")) return "decor";
        if (folder.equals("logic")) return "traps";
        if (folder.equals("tiles")) return tileGroup(base);
        if (folder.equals("particles") || folder.startsWith("particles/")) return "particles";
        if (folder.equals("buffs") || folder.equals("incursionperks") || folder.equals("achievements") || folder.equals("ui/mapicons")
                || folder.equals("biomes")) {
            return "icons";
        }
        if (folder.equals("player/eyes") || folder.equals("player/facialfeature") || folder.equals("player/skin")) return "look";
        return null;
    }

    public static String objectGroup(String name) {
        if (name.equals("christmastree")) return "decor";
        if (TREES.matcher(name).matches()) return "trees";
        if (WALLS.matcher(name).matches()) return "walls";
        if (ROCKS.matcher(name).matches()) return "rocks";
        if (crops().contains(name) || PLANTS.matcher(name).matches()) return "plants";
        if (TRAPS.matcher(name).matches()) return "traps";
        if (STATIONS.matcher(name).matches()) return "stations";
        if (LIGHTS.matcher(name).matches()) return "lights";
        if (FURNITURE.matcher(name).matches()) return "furniture";
        return "decor";
    }

    public static String tileGroup(String name) {
        String n = name.endsWith("_splat") ? name.substring(0, name.length() - 6) : name;
        // Cave rock floors are natural, even if their name says "tile"
        if (n.contains("rocktile") || n.equals("sandstonetile") || n.equals("deepsandstonetile")) return "terrain";
        if (!n.contains("path") && (n.contains("water") || n.contains("lava") || n.contains("ooze"))) return "liquids";
        if (n.contains("floor") || n.contains("path") || n.contains("brick") || n.contains("tile") || n.contains("gravel") || n.contains("farmland")
                || n.contains("carpet") || n.contains("cobble")) {
            return "floors";
        }
        return "terrain";
    }

    private static synchronized Set<String> crops() {
        if (crops == null) {
            // The vanilla crops, in case the registry can't be read; the registry adds those of other mods
            crops = new HashSet<>(Arrays.asList("beet", "cabbage", "carrot", "chilipepper", "coffee", "corn", "eggplant", "onion", "potato",
                    "pumpkin", "rice", "strawberry", "sugarbeet", "tomato", "wheat"));
            try {
                for (GameObject object : ObjectRegistry.getObjects()) {
                    if (!(object instanceof SeedObject)) continue;
                    Object name = Reflect.get(SeedObject.class, object, "textureName");
                    if (name instanceof String) crops.add((String) name);
                }
            } catch (Throwable t) {
                srs.core.SRS.warn("Could not read the crop textures: " + t);
            }
        }
        return crops;
    }

}
