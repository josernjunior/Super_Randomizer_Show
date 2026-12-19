package srs.core;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import srs.SRSSettings;
import srs.ai.ExtraAICatalog;

/**
 * The 15 ready-made settings of the settings screen: 10 difficulties (they only touch the challenge set, see
 * {@link #CHALLENGE_FIELDS}) and 5 chaos levels (they replace everything but the seed, the exclusions and the spoiler
 * flag, and leave the challenge set as the player had it, so the two kinds combine in any order). Pure data and logic: no client classes, so the headless
 * self test can run it. Names and summaries are stored in both languages as plain strings.
 */
public final class Presets {

    /** One ready-made setting. Difficulties are d1..d10, chaos levels c1..c5. */
    public static final class Preset {
        public final String id;
        public final String pt;
        public final String en;
        public final String summaryPt;
        public final String summaryEn;
        public final boolean chaos;

        Preset(String id, String pt, String en, String summaryPt, String summaryEn, boolean chaos) {
            this.id = id;
            this.pt = pt;
            this.en = en;
            this.summaryPt = summaryPt;
            this.summaryEn = summaryEn;
            this.chaos = chaos;
        }

        public String name(boolean portuguese) {
            return portuguese ? pt : en;
        }

        public String summary(boolean portuguese) {
            return portuguese ? summaryPt : summaryEn;
        }
    }

    /** Settings a chaos preset keeps as the player had them. */
    private static final List<String> KEPT = Collections.unmodifiableList(Arrays.asList(
            "seed", "excludeMobs", "excludeItems", "spoilerLog"));

    /** The challenge set: the only fields a difficulty changes. */
    public static final List<String> CHALLENGE_FIELDS;

    static {
        List<String> f = new ArrayList<String>();
        for (String g : new String[]{"enemyDamage", "bossDamage", "enemyHealth", "bossHealth", "enemyArmor", "bossArmor",
                "enemyKnockback", "bossKnockback", "weaponDamage"}) {
            f.add(g);
            f.add(g + "Mode");
            f.add(g + "Min");
            f.add(g + "Max");
        }
        f.addAll(Arrays.asList("extraAI", "extraAIMode", "extraAIList", "dropQuantities", "dropQuantityMin", "dropQuantityMax",
                "shopPrices", "shopPricesMin", "shopPricesMax", "recipesFreeRevivalPotion", "dragonSoulsDrops"));
        CHALLENGE_FIELDS = Collections.unmodifiableList(f);
    }

    private static final int AI_OFF = 0;
    private static final int AI_NOBOSS = 1;
    private static final int AI_ENEMIES = 2;

    private static final class Row {
        final String id, pt, en;
        final float[] dmg, hp, def, kb, weapon, drops, prices;
        final int ai;
        final boolean revive, souls;

        Row(String id, String pt, String en, float[] dmg, float[] hp, float[] def, float[] kb, float[] weapon, int ai,
                float[] drops, float[] prices, boolean revive, boolean souls) {
            this.id = id;
            this.pt = pt;
            this.en = en;
            this.dmg = dmg;
            this.hp = hp;
            this.def = def;
            this.kb = kb;
            this.weapon = weapon;
            this.ai = ai;
            this.drops = drops;
            this.prices = prices;
            this.revive = revive;
            this.souls = souls;
        }
    }

    private static float[] r(float min, float max) {
        return new float[]{min, max};
    }

    private static final Row[] ROWS = {
            new Row("d1", "Tranquilo", "Tranquil", r(0.3F, 0.4F), r(0.5F, 0.7F), r(0.5F, 0.7F), r(1.3F, 1.6F), r(1.3F, 2.0F), AI_OFF,
                    r(1.5F, 3.0F), r(0.4F, 0.7F), true, true),
            new Row("d2", "Leve", "Light", r(0.4F, 0.5F), r(0.6F, 0.8F), r(0.6F, 0.8F), r(1.2F, 1.4F), r(1.2F, 1.8F), AI_OFF,
                    r(1.2F, 2.8F), r(0.5F, 0.8F), true, true),
            new Row("d3", "Brando", "Mild", r(0.5F, 0.6F), r(0.7F, 0.9F), r(0.7F, 0.9F), r(1.0F, 1.3F), r(1.0F, 1.8F), AI_OFF,
                    r(0.8F, 2.5F), r(0.6F, 1.0F), true, true),
            new Row("d4", "Equilibrado", "Balanced", r(0.6F, 0.8F), r(0.8F, 1.2F), r(0.8F, 1.2F), r(0.8F, 1.2F), r(0.8F, 1.8F), AI_OFF,
                    r(0.4F, 2.5F), null, true, true),
            new Row("d5", "Firme", "Firm", r(0.8F, 1.0F), r(0.9F, 1.3F), r(0.9F, 1.3F), r(0.8F, 1.1F), r(0.8F, 1.4F), AI_NOBOSS,
                    r(0.4F, 2.0F), r(0.9F, 1.4F), true, true),
            new Row("d6", "\u00c1rduo", "Arduous", r(1.0F, 1.3F), r(1.0F, 1.5F), r(1.0F, 1.5F), r(0.7F, 1.0F), r(0.7F, 1.3F), AI_ENEMIES,
                    r(0.4F, 1.6F), r(1.0F, 1.6F), true, true),
            new Row("d7", "Severo", "Severe", r(1.2F, 1.6F), r(1.2F, 1.8F), r(1.1F, 1.7F), r(0.6F, 0.9F), r(0.7F, 1.2F), AI_ENEMIES,
                    r(0.4F, 1.4F), r(1.2F, 1.8F), true, true),
            new Row("d8", "Implac\u00e1vel", "Relentless", r(1.4F, 1.9F), r(1.4F, 2.1F), r(1.3F, 2.0F), r(0.5F, 0.8F), r(0.6F, 1.1F), AI_ENEMIES,
                    r(0.3F, 1.2F), r(1.4F, 2.2F), false, false),
            new Row("d9", "Hiper", "Hyper", r(1.6F, 2.3F), r(1.7F, 2.5F), r(1.5F, 2.3F), r(0.4F, 0.7F), r(0.6F, 1.0F), AI_ENEMIES,
                    r(0.3F, 1.0F), r(1.6F, 2.6F), false, false),
            new Row("d10", "Supremo", "Supreme", r(2.0F, 3.0F), r(2.0F, 3.0F), r(1.8F, 2.8F), r(0.2F, 0.5F), r(0.5F, 0.9F), AI_ENEMIES,
                    r(0.2F, 0.8F), r(2.0F, 3.0F), false, false),
    };

    private static final String[][] CHAOS = {
            {"c1", "Ordem", "Order",
                    "Quase nada troca: s\u00f3 onde os mobs aparecem (sem chefes) e os drops por grupo",
                    "Almost nothing swaps: only where mobs spawn (no bosses) and drops by group"},
            {"c2", "Varia\u00e7\u00e3o", "Variation",
                    "O padr\u00e3o do mod",
                    "The mod defaults"},
            {"c3", "Desordem", "Disorder",
                    "Receitas 50% na mesma esta\u00e7\u00e3o, lojas por NPC, visuais, sons, tradu\u00e7\u00f5es e mundo respeitoso",
                    "Recipes 50% same station, shops by NPC, visuals, sounds, translations and respectful world"},
            {"c4", "Turbul\u00eancia", "Turbulence",
                    "Drops totalmente aleat\u00f3rios, receitas 100%, visuais em qualquer um, proj\u00e9teis, mundo e Dungeon",
                    "Fully random drops, recipes 100%, any visuals, projectiles, world and Dungeon"},
            {"c5", "Caos Absoluto", "Absolute Chaos",
                    "Tudo no m\u00e1ximo: todas as trocas, todos os biomas, visuais redimensionados, tradu\u00e7\u00f5es de todos os idiomas (em Troca de Todos os Biomas, Dungeon, incurs\u00f5es e densidade n\u00e3o valem)",
                    "Everything at the maximum: all swaps, every biome, resized visuals, words from every language (in All Biome Swap, Dungeon, incursions and density do not apply)"},
    };

    private static final List<Preset> DIFFICULTIES;
    private static final List<Preset> CHAOS_LIST;

    static {
        List<Preset> d = new ArrayList<Preset>();
        for (Row row : ROWS) {
            String pt = "Inimigos: dano " + range(row.dmg, true) + ", vida " + range(row.hp, true) + " | Armas " + range(row.weapon, true)
                    + " | Drops " + range(row.drops, true) + " | " + aiText(row.ai, true);
            String en = "Enemies: damage " + range(row.dmg, false) + ", health " + range(row.hp, false) + " | Weapons " + range(row.weapon, false)
                    + " | Drops " + range(row.drops, false) + " | " + aiText(row.ai, false);
            d.add(new Preset(row.id, row.pt, row.en, pt, en, false));
        }
        DIFFICULTIES = Collections.unmodifiableList(d);
        List<Preset> c = new ArrayList<Preset>();
        for (String[] row : CHAOS) c.add(new Preset(row[0], row[1], row[2], row[3], row[4], true));
        CHAOS_LIST = Collections.unmodifiableList(c);
    }

    private static String range(float[] r, boolean pt) {
        String s = "x" + num(r[0]) + "-" + num(r[1]);
        return pt ? s.replace('.', ',') : s;
    }

    private static String num(float v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static String aiText(int ai, boolean pt) {
        if (ai == AI_OFF) return pt ? "sem IA extra" : "no extra AI";
        if (ai == AI_NOBOSS) return pt ? "IA extra sem chefes" : "extra AI, no bosses";
        return pt ? "IA extra com chefes" : "extra AI with bosses";
    }

    private Presets() {
    }

    public static List<Preset> difficulties() {
        return DIFFICULTIES;
    }

    public static List<Preset> chaos() {
        return CHAOS_LIST;
    }

    private static Row row(String id) {
        for (Row r : ROWS) if (r.id.equals(id)) return r;
        throw new IllegalArgumentException(id);
    }

    /** Applies a preset to the settings in place. A difficulty only touches {@link #CHALLENGE_FIELDS}. */
    public static void apply(Preset p, SRSSettings s) {
        if (!p.chaos) {
            applyChallenge(row(p.id), s);
            return;
        }
        long seed = s.seed;
        String excludeMobs = s.excludeMobs;
        String excludeItems = s.excludeItems;
        boolean spoilerLog = s.spoilerLog;
        SRSSettings challenge = new SRSSettings();
        copyFields(s, challenge);
        copyAll(new SRSSettings(), s);
        applyChaosRow(p.id, s);
        copyFields(challenge, s);
        s.seed = seed;
        s.excludeMobs = excludeMobs;
        s.excludeItems = excludeItems;
        s.spoilerLog = spoilerLog;
    }

    /** Copies only the challenge set from one settings object to another. */
    private static void copyFields(SRSSettings from, SRSSettings to) {
        for (Field f : SRSSettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            if (!CHALLENGE_FIELDS.contains(f.getName())) continue;
            try {
                f.set(to, f.get(from));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(f.getName(), e);
            }
        }
    }

    private static void copyAll(SRSSettings from, SRSSettings to) {
        for (Field f : SRSSettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            try {
                f.set(to, f.get(from));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(f.getName(), e);
            }
        }
    }

    private static void applyChallenge(Row r, SRSSettings s) {
        s.enemyDamage = true;
        s.enemyDamageMode = "preswap";
        s.enemyDamageMin = r.dmg[0];
        s.enemyDamageMax = r.dmg[1];
        s.bossDamage = true;
        s.bossDamageMode = "preswap";
        s.bossDamageMin = r.dmg[0];
        s.bossDamageMax = r.dmg[1];
        s.enemyHealth = true;
        s.enemyHealthMode = "preswap";
        s.enemyHealthMin = r.hp[0];
        s.enemyHealthMax = r.hp[1];
        s.bossHealth = true;
        s.bossHealthMode = "preswap";
        s.bossHealthMin = r.hp[0];
        s.bossHealthMax = r.hp[1];
        s.enemyArmor = true;
        s.enemyArmorMode = "preswap";
        s.enemyArmorMin = r.def[0];
        s.enemyArmorMax = r.def[1];
        s.bossArmor = true;
        s.bossArmorMode = "preswap";
        s.bossArmorMin = r.def[0];
        s.bossArmorMax = r.def[1];
        s.enemyKnockback = true;
        s.enemyKnockbackMode = "preswap";
        s.enemyKnockbackMin = r.kb[0];
        s.enemyKnockbackMax = r.kb[1];
        s.bossKnockback = true;
        s.bossKnockbackMode = "preswap";
        s.bossKnockbackMin = r.kb[0];
        s.bossKnockbackMax = r.kb[1];
        s.weaponDamage = true;
        s.weaponDamageMode = "multiplier";
        s.weaponDamageMin = r.weapon[0];
        s.weaponDamageMax = r.weapon[1];
        s.extraAI = r.ai != AI_OFF;
        s.extraAIMode = r.ai == AI_NOBOSS ? ExtraAICatalog.NOBOSS : ExtraAICatalog.ENEMIES;
        s.extraAIList = ExtraAICatalog.DEFAULT_LIST;
        s.dropQuantities = true;
        s.dropQuantityMin = r.drops[0];
        s.dropQuantityMax = r.drops[1];
        s.shopPrices = r.prices != null; // no prices: the mod default (off, 0.5-1.5)
        s.shopPricesMin = r.prices != null ? r.prices[0] : 0.5F;
        s.shopPricesMax = r.prices != null ? r.prices[1] : 1.5F;
        s.recipesFreeRevivalPotion = r.revive;
        s.dragonSoulsDrops = r.souls;
    }

    private static final String ALL_DROP_GROUPS = "enemies,bosses,critters,animals,rocks,trees,plants,crops,walls";
    private static final String ALL_SOUND_CATEGORIES = SRSSettings.DEFAULT_SOUND_CATEGORIES + ",notes";

    /**
     * Everything a chaos level changes beyond the mod defaults (the settings already hold the defaults here).
     * A chaos never sets challenge fields: apply() puts the challenge set back after this.
     */
    private static void applyChaosRow(String id, SRSSettings s) {
        if ("c1".equals(id)) {
            s.bossPool = "";
            s.visuals = false;
            s.funnyBuggedSwap = false;
            s.sounds = false;
            s.translations = false;
            s.recipes = false;
            s.shops = false;
            s.projectiles = false;
            s.questRewards = false;
            s.fishingBaitPower = false;
            s.fishingRodPower = false;
            s.fishingCatches = false;
            s.critChance = false;
            s.armorSetBonuses = false;
            s.equipmentEffects = false;
            s.equipmentDamage = false;
            s.enchantScrolls = false;
            s.randomItemDrop = false;
            s.worldGen = false;
        } else if ("c3".equals(id)) {
            s.recipes = true;
            s.recipesSameStation = true;
            s.recipesShuffleLevel = 0.5F;
            s.shops = true;
            s.shopsMode = "npcs";
            s.visuals = true;
            s.visualMode = "groups";
            s.visualRotation = true;
            s.sounds = true;
            s.soundRotation = true;
            s.worldGen = true;
            s.worldGenMode = "respectful";
            s.translations = true;
            s.translationMode = "entries";
        } else if ("c4".equals(id)) {
            s.drops = true;
            s.dropsMode = "all";
            s.dropGroups = ALL_DROP_GROUPS;
            s.recipes = true;
            s.recipesSameStation = false;
            s.recipesShuffleLevel = 1.0F;
            s.shops = true;
            s.shopsMode = "npcs";
            s.visuals = true;
            s.visualMode = "any";
            s.visualRotation = true;
            s.funnyBuggedSwap = true;
            s.sounds = true;
            s.soundRotation = true;
            s.translations = true;
            s.translationMode = "words";
            s.projectiles = true;
            s.projectileSpeed = true;
            s.projectileSpeedMin = 0.7F;
            s.projectileSpeedMax = 1.5F;
            s.worldGen = true;
            s.worldGenMode = "category";
            s.worldGenDungeons = true;
            s.questRewards = true;
            s.fishingCatches = true;
            s.fishingCatchesMode = "all";
            s.randomItemDropChance = 0.02F;
        } else if ("c5".equals(id)) {
            s.mobSpawns = true;
            s.drops = true;
            s.dropsMode = "all";
            s.dropGroups = ALL_DROP_GROUPS;
            s.randomItemDropChance = 0.05F;
            s.recipes = true;
            s.recipesSameStation = false;
            s.recipesShuffleLevel = 1.0F;
            s.shops = true;
            s.shopsMode = "npcs";
            s.visuals = true;
            s.visualMode = "anyresize";
            s.visualRotation = true;
            s.funnyBuggedSwap = true;
            s.sounds = true;
            s.soundCategories = ALL_SOUND_CATEGORIES;
            s.soundRotation = true;
            s.translations = true;
            s.translationMode = "wordsall";
            s.projectiles = true;
            s.projectileSpeed = true;
            s.projectileSpeedMin = 0.5F;
            s.projectileSpeedMax = 2.0F;
            s.critChance = true;
            s.weaponCritMax = 0.3F;
            s.equipmentCritMultMax = 5.0F;
            s.equipmentCritBonusMax = 0.1F;
            s.armorSetBonuses = true;
            s.armorSetBonusMode = "swap";
            s.equipmentEffects = true;
            s.equipmentEffectsMode = "all";
            s.equipmentDamage = true;
            s.equipmentDamageMultMax = 4.0F;
            s.enchantScrolls = true;
            s.enchantScrollsMin = 0.1F;
            s.enchantScrollsMax = 4.0F;
            s.questRewards = true;
            s.fishingBaitPowerMin = 0.5F;
            s.fishingBaitPowerMax = 2.0F;
            s.fishingRodPowerMin = 0.5F;
            s.fishingRodPowerMax = 2.0F;
            s.fishingCatches = true;
            s.fishingCatchesMode = "all";
            s.worldGen = true;
            s.worldGenMode = "allbiomes";
            s.worldGenDungeons = true;
            s.worldGenIncursions = true;
            s.worldGenDensity = 0.6F;
        }
        // c2: the mod defaults
    }

    // ---- recognizing a configuration ----

    /** The difficulty the settings match, or null. */
    public static Preset matchingDifficulty(SRSSettings s) {
        for (Preset p : DIFFICULTIES) if (matches(p, s)) return p;
        return null;
    }

    /** The chaos level the settings match, or null. */
    public static Preset matchingChaos(SRSSettings s) {
        for (Preset p : CHAOS_LIST) if (matches(p, s)) return p;
        return null;
    }

    /** Name of the preset(s) the settings match: a difficulty, a chaos level, "chaos + difficulty" or "Custom". */
    public static String matchName(SRSSettings s, boolean portuguese) {
        Preset diff = matchingDifficulty(s);
        Preset chaos = matchingChaos(s);
        if (chaos != null && diff != null) return chaos.name(portuguese) + " + " + diff.name(portuguese);
        if (diff != null) return diff.name(portuguese);
        if (chaos != null) return chaos.name(portuguese);
        return portuguese ? "Personalizada" : "Custom";
    }

    private static boolean matches(Preset p, SRSSettings s) {
        if (!p.chaos) return sameFields(rowSettings(p.id), s, true, false);
        SRSSettings ref = new SRSSettings();
        copyAll(s, ref);
        apply(p, ref);
        return sameFields(ref, s, false, true);
    }

    private static SRSSettings rowSettings(String id) {
        SRSSettings s = new SRSSettings();
        applyChallenge(row(id), s);
        return s;
    }

    /** Compares the challenge set only (challengeOnly) or everything but the challenge set and the kept fields (rest). */
    private static boolean sameFields(SRSSettings a, SRSSettings b, boolean challengeOnly, boolean rest) {
        boolean extraOn = a.extraAI && b.extraAI;
        for (Field f : SRSSettings.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            String name = f.getName();
            boolean challenge = CHALLENGE_FIELDS.contains(name);
            if (challenge ? !challengeOnly : !rest) continue;
            if (!challenge && KEPT.contains(name)) continue;
            // Mode and list of the extra AIs only count while the option is on
            if (("extraAIMode".equals(name) || "extraAIList".equals(name)) && !extraOn) continue;
            try {
                if (!sameValue(name, f.get(a), f.get(b))) return false;
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(name, e);
            }
        }
        return true;
    }

    private static boolean sameValue(String name, Object x, Object y) {
        if (x instanceof Float) {
            float a = (Float) x;
            float b = (Float) y;
            if (name.endsWith("Min") || name.endsWith("Max")) return Math.round(a * 20F) == Math.round(b * 20F);
            return Math.abs(a - b) < 0.0001F;
        }
        if (x instanceof String) {
            String a = (String) x;
            String b = (String) y;
            if (name.endsWith("Pool") || name.endsWith("Groups") || name.endsWith("Folders") || name.endsWith("Categories")
                    || name.endsWith("List") || name.startsWith("exclude")) {
                Set<String> sa = SRS.parseList(a);
                Set<String> sb = SRS.parseList(b);
                return sa.equals(sb);
            }
            return a.equalsIgnoreCase(b);
        }
        return x.equals(y);
    }
}
