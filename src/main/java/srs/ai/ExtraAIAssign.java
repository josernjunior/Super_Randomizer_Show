package srs.ai;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map;
import necesse.engine.registries.ClassIDDataContainer;
import necesse.engine.registries.MobRegistry;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.PlayerMob;
import necesse.entity.mobs.SimpleChainChildMob;
import necesse.entity.mobs.WormMobBody;
import necesse.entity.mobs.WormMobHead;
import necesse.entity.mobs.AscendedPylonDummyMob;
import necesse.entity.mobs.BannerOfWarDummyMob;
import necesse.entity.mobs.TrainingDummyMob;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.entity.mobs.hostile.ItemAttackerRaiderMob;
import necesse.entity.mobs.hostile.bosses.ReturnPortalMob;
import srs.core.MobPools;
import srs.core.MobPools.Pool;
import srs.core.SRS;
import srs.core.SeedRandom;
import srs.core.Spoiler;
import srs.ui.MobChoices;

/**
 * 1.3 - Extra AIs: which mob type gets which extra behavior. The decision ({@link #pick}) is pure: it only depends on
 * the seed, the string ID, the mode and the ticked AIs. {@link #build()} turns it into an array by numeric mob ID,
 * which {@link #typeAI} reads (it's called every AI tick, on server and client).
 */
public final class ExtraAIAssign {

    public enum Kind {
        NONE, HOSTILE, BOSS, NPC
    }

    /** Mobs that never walk although their speed is not 0 in the template (none known: the Mutant Hydra's is 0). */
    private static final Set<String> NO_MOVE = Collections.unmodifiableSet(new HashSet<String>(Collections.<String>emptyList()));

    private static volatile byte[] typeAI = new byte[0];
    /** By numeric mob ID: the type gets its AI as a town NPC ({@link Kind#NPC}), so it only acts while not hostile. */
    private static volatile boolean[] npcType = new boolean[0];
    private static volatile boolean enabled;

    private ExtraAIAssign() {
    }

    private static boolean isStaticFlag(Mob mob) {
        try {
            Field f = Mob.class.getDeclaredField("isStatic");
            f.setAccessible(true);
            return f.getBoolean(mob);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isRaider(Mob mob) {
        return mob instanceof ItemAttackerRaiderMob || mob.getClass().getSimpleName().endsWith("RaiderMob");
    }

    /** What kind of fighter a mob type is, from its template (a mob made with a null level). */
    public static Kind kindOf(Mob template) {
        if (template == null) return Kind.NONE;
        String id = template.getStringID();
        if (template instanceof PlayerMob || template instanceof WormMobBody || template instanceof SimpleChainChildMob) return Kind.NONE;
        boolean fighter = MobPools.isFighter(id);
        if (MobChoices.isBossPart(id) && !fighter) return Kind.NONE;
        if (MobPools.fighters(id) != null) return Kind.NONE;
        if (template instanceof ReturnPortalMob || template instanceof TrainingDummyMob || template instanceof BannerOfWarDummyMob
                || template instanceof AscendedPylonDummyMob) return Kind.NONE;
        // Real bosses (and boss fighters) are static or invulnerable until they wake, so only the rest is judged by it
        if (!template.isBoss() && !fighter && (isStaticFlag(template) || !template.canTakeDamage())) return Kind.NONE;
        Pool pool = MobPools.poolOf(id);
        if (pool == Pool.CRITTER || pool == Pool.ANIMAL) return Kind.NONE;
        if (template.isBoss() || fighter) return Kind.BOSS;
        if (template.isHostile) return Kind.HOSTILE;
        if (template instanceof HumanMob) return Kind.NPC;
        return Kind.NONE;
    }

    public static boolean canMove(Mob template) {
        return template != null && template.getSpeed() > 0 && !NO_MOVE.contains(template.getStringID());
    }

    public static boolean movementCompatible(Mob template) {
        return canMove(template) && !(template instanceof WormMobHead);
    }

    /** The AI this type gets in this mode, or null. Pure: same inputs, same answer. */
    public static String pick(String stringID, Mob template, String mode, Set<String> enabledAIs) {
        Kind kind = kindOf(template);
        if (kind == Kind.NONE) return null;
        if (ExtraAICatalog.WITHNPCS.equals(mode)) {
            // everything accepted
        } else if (ExtraAICatalog.NOBOSS.equals(mode)) {
            if (kind != Kind.HOSTILE) return null;
            if (MobPools.poolOf(stringID) != Pool.HOSTILE && !isRaider(template)) return null;
        } else {
            if (kind != Kind.HOSTILE && kind != Kind.BOSS) return null;
        }
        boolean moves = movementCompatible(template);
        List<String> candidates = new ArrayList<String>();
        for (String ai : ExtraAICatalog.IDS) {
            if (!enabledAIs.contains(ai)) continue;
            if (!moves && ExtraAICatalog.MOVEMENT.contains(ai)) continue;
            candidates.add(ai);
        }
        if (candidates.isEmpty()) return null;
        return candidates.get(SeedRandom.rng("extraai:" + stringID).nextInt(candidates.size()));
    }

    /** Fills the lookup by numeric mob ID and writes the spoiler. Runs on server and client (postInit). */
    public static void build() {
        enabled = false;
        typeAI = new byte[0];
        npcType = new boolean[0];
        if (!SRS.settings().extraAI) return;
        String mode = SRS.settings().extraAIMode;
        if (!ExtraAICatalog.NOBOSS.equals(mode) && !ExtraAICatalog.WITHNPCS.equals(mode)) mode = ExtraAICatalog.ENEMIES;
        Set<String> marked = SRS.parseList(SRS.settings().extraAIList);
        byte[] out = new byte[MobRegistry.getMobs().size()];
        Arrays.fill(out, (byte) -1);
        boolean[] npcOut = new boolean[out.length];
        List<String> ids = new ArrayList<String>();
        for (ClassIDDataContainer<Mob> c : MobRegistry.getMobs()) ids.add(c.getIDData().getStringID());
        Collections.sort(ids);
        List<String> never = new ArrayList<String>();
        List<String> still = new ArrayList<String>();
        Map<String, String> assigned = new TreeMap<String, String>();
        for (String id : ids) {
            Mob template;
            try {
                template = MobRegistry.getMob(id, null);
            } catch (Throwable t) {
                continue;
            }
            if (template == null) continue;
            // A level-less template of a modded mob may throw in isBoss/canTakeDamage/getSpeed: that type gets no AI
            try {
                Kind kind = kindOf(template);
                if (kind == Kind.NONE) {
                    never.add(id);
                    continue;
                }
                boolean moves = movementCompatible(template);
                String ai = pick(id, template, mode, marked);
                if (!moves) still.add(id);
                if (ai == null) continue;
                int numeric = MobRegistry.getMobID(id);
                if (numeric < 0 || numeric >= out.length) continue;
                out[numeric] = (byte) ExtraAICatalog.IDS.indexOf(ai);
                npcOut[numeric] = kind == Kind.NPC;
                assigned.put(id, ai);
            } catch (Throwable t) {
                SRS.warn("IAs extras: " + id + " ficou sem IA extra, o molde lancou " + t);
            }
        }
        npcType = npcOut;
        typeAI = out;
        enabled = true;
        List<String> lines = Spoiler.section("1.3 - IAs extras (modo " + mode + ")");
        lines.add("IAs marcadas: " + join(marked));
        lines.add("Nunca recebem (nao combatentes): " + join(never));
        lines.add("Sem movimento (sem IAs de movimento): " + join(still));
        for (Map.Entry<String, String> e : assigned.entrySet()) {
            lines.add(e.getKey() + " -> " + e.getValue() + " (" + ExtraAICatalog.plainName(e.getValue()) + ")");
        }
        SRS.log("IAs extras: " + assigned.size() + " tipos com IA no modo " + mode);
    }

    private static String join(java.util.Collection<String> ids) {
        StringBuilder sb = new StringBuilder();
        for (String s : ids) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(s);
        }
        return sb.toString();
    }

    /** The extra AI of this mob's type, or null (also when the feature is off). A plain array lookup. */
    public static String typeAI(Mob mob) {
        if (!enabled || mob == null) return null;
        byte[] a = typeAI;
        int id = mob.getID();
        if (id < 0 || id >= a.length) return null;
        int i = a[id];
        return i < 0 ? null : ExtraAICatalog.IDS.get(i);
    }

    /** True when this mob's type gets its extra AI as a town NPC (only while the feature is on). */
    public static boolean isNpcType(Mob mob) {
        if (!enabled || mob == null) return false;
        boolean[] a = npcType;
        int id = mob.getID();
        return id >= 0 && id < a.length && a[id];
    }
}
