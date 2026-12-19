package srs.ai;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;
import necesse.engine.registries.MobRegistry;
import necesse.engine.world.WorldSettings;
import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import necesse.entity.mobs.ai.behaviourTree.BehaviourTreeAI;
import necesse.entity.mobs.ai.behaviourTree.Blackboard;
import necesse.entity.mobs.buffs.ActiveBuff;
import necesse.entity.mobs.buffs.staticBuffs.Buff;
import necesse.entity.mobs.friendly.human.HumanMob;
import necesse.level.maps.Level;
import srs.core.SRS;
import srs.random.MobDamageRandomizer;

/**
 * 1.3 - Extra AIs at runtime: a layer over the original AI, never in its place. The hook on exit of
 * {@code BehaviourTreeAI.tick()} (server only, the mob's own {@code mob.ai} only) runs the mob's {@link Behaviour}
 * with the target the original AI chose; hits, lethal health, death and knockback reach it through thin patches.
 * Per mob data ({@link State}) is in memory only. A behaviour that throws is turned off for that mob and logged once
 * per AI.
 */
public final class ExtraAIRuntime {

    /** Self test: makes the next {@link #tickWith} throw inside the protected block. */
    public static boolean testThrow;

    /** What {@link #testThrow} throws (its name keeps "Exception" out of the self test's log). */
    static final class TestFault extends RuntimeException {
        TestFault() {
            super("falha de teste do srs test");
        }
    }

    private static final Map<String, Behaviour> BEHAVIOURS = new HashMap<String, Behaviour>();

    static {
        ReactiveBehaviours.registerAll(BEHAVIOURS);
        SpawningBehaviours.registerAll(BEHAVIOURS);
        MovementBehaviours.registerAll(BEHAVIOURS);
    }

    private static final Map<Mob, State> STATES = Collections.synchronizedMap(new WeakHashMap<Mob, State>());
    private static final Set<String> WARNED = Collections.synchronizedSet(new HashSet<String>());
    private static volatile int warnings;
    /** Some mob has a forced AI (self test): only then is the state map read to find a mob's AI. */
    private static volatile boolean anyForced;
    /** On while a behaviour hits back (Porcupine): hits made meanwhile call no behaviour, so two never ping-pong. */
    private static boolean reflecting;

    private static final String[] TARGET_KEYS = {"currentTarget", "chaserTarget", "focusTarget"};

    private ExtraAIRuntime() {
    }

    public static Behaviour behaviour(String id) {
        return id == null ? null : BEHAVIOURS.get(id);
    }

    /** The mob's extra AI: the forced one (self test), else its type's, else null. */
    static String aiOf(Mob mob) {
        if (anyForced) {
            State s = STATES.get(mob);
            if (s != null && s.forced != null) return s.forced;
        }
        return ExtraAIAssign.typeAI(mob);
    }

    /** The mob's state, or null if its extra AI never ran. */
    public static State state(Mob mob) {
        return mob == null ? null : STATES.get(mob);
    }

    private static State stateFor(Mob mob) {
        synchronized (STATES) {
            State s = STATES.get(mob);
            if (s == null) {
                s = new State();
                s.npc = ExtraAIAssign.isNpcType(mob);
                STATES.put(mob, s);
            }
            return s;
        }
    }

    /** Self test: gives this mob that AI (works with {@code extraAI} off), with a fresh state. */
    public static void force(Mob mob, String id) {
        State s = new State();
        s.forced = id;
        try {
            s.npc = ExtraAIAssign.kindOf(MobRegistry.getMob(mob.getStringID(), null)) == ExtraAIAssign.Kind.NPC;
        } catch (Throwable t) {
            s.npc = false;
        }
        STATES.put(mob, s);
        anyForced = true;
    }

    /** Self test: forgets every forced AI, so the AI ticks stop reading the state map. */
    public static void clearForced() {
        synchronized (STATES) {
            for (State s : STATES.values()) s.forced = null;
        }
        anyForced = false;
    }

    public static boolean wasWarned(String id) {
        return WARNED.contains(id);
    }

    /** How many warnings were logged (one per AI ID at most). */
    public static int warnings() {
        return warnings;
    }

    /** The damage measured for the mob's type (5.2/5.3), or 20 when it was never measured. */
    public static float baseDamage(Mob mob) {
        Float f = mob == null ? null : MobDamageRandomizer.getBaseDamage(mob.getStringID());
        return f == null ? 20.0F : f;
    }

    /** Whether this mob may use its extra AI right now: town NPCs only while not hostile, followers only if human. */
    private static boolean acts(Mob mob, State s) {
        if (s.disabled || mob.isPlayer) return false;
        if (s.npc && mob.isHostile) return false;
        return !mob.isFollowing() || mob instanceof HumanMob;
    }

    private static void disable(Mob mob, String id, State s, Throwable t) {
        s.disabled = true;
        if (WARNED.add(id)) {
            warnings++;
            StackTraceElement[] trace = t.getStackTrace();
            SRS.warn("IA extra " + id + " lancou excecao em " + mob.getStringID() + " e foi desligada para esse mob: " + t
                    + (trace.length > 0 ? " em " + trace[0] : ""));
        }
        stop(mob, id, s);
    }

    /**
     * The extra AI won't run for this mob now (it doesn't act, mob AI is off, or the AI was turned off): a movement
     * effect under way ends here (the Brain Sucker lets go where the mob fits), since no tick of the AI will end it.
     */
    private static void stop(Mob mob, String id, State s) {
        if (s == null || !ExtraAICatalog.MOVEMENT.contains(id) || (!s.isAttached() && s.phase == 0)) return;
        try {
            MovementBehaviours.stop(mob, s);
        } catch (Throwable t) {
            s.setAttached(null);
            s.phase = 0;
        }
    }

    // ===== Hooks =====

    /** Mob.sendNextMovementPacket / nextMovementPacketDirect (protected), or null if the game changed them. */
    private static final Field PACKET = mobField("sendNextMovementPacket");
    private static final Field PACKET_DIRECT = mobField("nextMovementPacketDirect");

    private static Field mobField(String name) {
        try {
            Field f = Mob.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getType() == boolean.class ? f : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Whether this AI is the mob's own ({@code mob.ai}). A settler practicing on a training dummy
     * ({@code PracticeOnDummyTileLevelJob}) ticks a second {@code BehaviourTreeAI} of its own, inside its real AI's
     * tick, targeting the dummy: the extra AI never runs for that one, so it neither fights the dummy nor ticks twice.
     */
    private static boolean ownAI(BehaviourTreeAI<?> ai) {
        return ai != null && ai.mob != null && ai == ai.mob.ai;
    }

    /** Enter of BehaviourTreeAI.tick(): {@link #beforeAITick(Mob)} for the mob's own AI only. */
    public static void beforeAITick(BehaviourTreeAI<?> ai) {
        if (ownAI(ai)) beforeAITick(ai.mob);
    }

    /** Exit of BehaviourTreeAI.tick(): {@link #afterAITick(Mob, Blackboard)} for the mob's own AI only. */
    public static void afterAITick(BehaviourTreeAI<?> ai) {
        if (ownAI(ai)) afterAITick(ai.mob, ai.blackboard);
    }

    /**
     * Enter of the mob's own AI tick: for a mob a movement AI steered last tick, remembers whether a movement packet
     * was already due before the original AI runs (such a packet is never dropped, see {@link #settlePacket}).
     */
    static void beforeAITick(Mob mob) {
        if (mob == null || PACKET == null) return;
        // A mob without extra AI (every mob while the feature is off) never reads the synchronized state map
        if (!anyForced && ExtraAIAssign.typeAI(mob) == null) return;
        State s = STATES.get(mob);
        if (s == null || s.overlayTick != s.ticks) return;
        try {
            s.packetBefore = PACKET.getBoolean(mob);
        } catch (Throwable t) {
            s.packetBefore = true;
        }
    }

    /**
     * After the extra AI ticked: the original AI's mover rewrites the movement every tick, so putting back the same
     * steered destination as last tick flags a movement packet although clients already have that movement. That
     * packet is dropped, only when nothing else asked for one: none was due before the AI tick, none is direct.
     */
    static void settlePacket(Mob mob, State s) {
        boolean before = s.packetBefore;
        s.packetBefore = true;
        if (before || !s.steerReused || s.overlayTick != s.ticks || PACKET == null || PACKET_DIRECT == null) return;
        try {
            if (!PACKET_DIRECT.getBoolean(mob)) PACKET.setBoolean(mob, false);
        } catch (Throwable t) {
            // Keep the packet
        }
    }

    /** Exit of the mob's own AI tick: the original AI ran; runs the extra AI with its target. Public for the self test. */
    public static void afterAITick(Mob mob, Blackboard<?> bb) {
        if (mob == null) return;
        String id = aiOf(mob);
        if (id == null || mob.isPlayer || mob.isClient()) return;
        State s = stateFor(mob);
        WorldSettings settings = mob.getWorldSettings();
        if ((settings != null && settings.disableMobAI) || !acts(mob, s)) {
            stop(mob, id, s);
            return;
        }
        tickWith(mob, target(mob, bb));
        settlePacket(mob, s);
    }

    /** Self test: the hook's body with this target, the movement packet flag included (enter, original AI, exit). */
    public static void hookTickForTest(Mob mob, Mob target, Runnable originalAI) {
        beforeAITick(mob);
        originalAI.run();
        State s = stateFor(mob);
        tickWith(mob, target);
        settlePacket(mob, s);
    }

    /** Self test: whether a movement packet is due for the mob (and, with {@code clear}, marks it sent). */
    public static boolean packetDueForTest(Mob mob, boolean clear) {
        if (PACKET == null) return true;
        try {
            boolean due = PACKET.getBoolean(mob);
            if (clear) {
                PACKET.setBoolean(mob, false);
                if (PACKET_DIRECT != null) PACKET_DIRECT.setBoolean(mob, false);
            }
            return due;
        } catch (Throwable t) {
            return true;
        }
    }

    private static Mob target(Mob mob, Blackboard<?> bb) {
        if (bb == null) return null;
        Mob target = null;
        for (String key : TARGET_KEYS) {
            target = bb.getObject(Mob.class, key);
            if (target != null) break;
        }
        if (target == null || target == mob) return null;
        if (target.removed() || target.getHealth() <= 0 || !mob.isSamePlace(target)) return null;
        return target;
    }

    /** One tick of the mob's extra AI with this target (null: not fighting). The hook's body; the self test calls it directly. */
    public static void tickWith(Mob mob, Mob target) {
        String id = aiOf(mob);
        if (id == null) return;
        State s = stateFor(mob);
        if (s.disabled) return;
        s.ticks++;
        s.inCombat = target != null;
        s.setLastTarget(target);
        try {
            if (s.pendingRevive) ReactiveBehaviours.revive(mob, s);
            if (testThrow) throw new TestFault();
            Behaviour b = behaviour(id);
            if (b != null) b.tick(mob, target, s);
        } catch (Throwable t) {
            disable(mob, id, s, t);
        }
    }

    /** Enter of Mob.isServerHit, after the enemy damage randomizer: the attack owner's extra AI may scale its damage. */
    public static GameDamage scaleOutgoing(GameDamage damage, Attacker attacker) {
        if (damage == null || attacker == null || reflecting || !MobDamageRandomizer.isOutermostHit()) return damage;
        try {
            Mob owner = attacker.getAttackOwner();
            if (owner == null) return damage;
            String id = aiOf(owner);
            if (id == null) return damage;
            State s = STATES.get(owner);
            if (s != null && !acts(owner, s)) return damage;
            float multiplier = ReactiveBehaviours.outgoingMultiplier(id, owner);
            return multiplier == 1.0F ? damage : damage.setDamage(damage.damage * multiplier);
        } catch (Throwable t) {
            return damage;
        }
    }

    /** Exit of Mob.isServerHit (server only). Runs before the damage randomizer's exit, so a hit back is never rescaled. */
    public static void afterHit(Mob target, Attacker attacker, MobWasHitEvent event) {
        if (target == null) return;
        try {
            if (!target.isServer()) return;
            String targetAI = aiOf(target);
            State ts = targetAI == null ? null : stateFor(target);
            if (ts != null && ts.pendingRevive && !ts.disabled) {
                try {
                    ReactiveBehaviours.revive(target, ts);
                } catch (Throwable t) {
                    disable(target, targetAI, ts, t);
                }
            }
            if (reflecting || event == null || event.wasPrevented) return;
            Mob owner = attacker == null ? null : attacker.getAttackOwner();
            if (owner != null && owner != target) {
                String ownerAI = aiOf(owner);
                Behaviour b = behaviour(ownerAI);
                if (b != null) {
                    State os = stateFor(owner);
                    if (acts(owner, os)) {
                        try {
                            b.onDealt(owner, target, event, os);
                        } catch (Throwable t) {
                            disable(owner, ownerAI, os, t);
                        }
                    }
                }
            }
            Behaviour b = behaviour(targetAI);
            if (b != null && acts(target, ts)) {
                try {
                    b.onTaken(target, attacker, event, ts);
                } catch (Throwable t) {
                    disable(target, targetAI, ts, t);
                }
            }
        } catch (Throwable t) {
            // Never let the extra AI break a hit
        }
    }

    /** A hit back from {@code mob} at {@code victim} (Porcupine): behaviours stay out of it, so it can't bounce. */
    static void hitBack(Mob mob, Mob victim, GameDamage damage) {
        if (reflecting) return;
        reflecting = true;
        try {
            victim.isServerHit(damage, victim.x - mob.x, victim.y - mob.y, 0.0F, mob);
        } finally {
            reflecting = false;
        }
    }

    /**
     * Enter of Mob.setHealthHidden: a lethal health on the server may be changed by the extra AI (Nine Lives). Only
     * for a death someone caused (an attacker) that the game will apply ({@code canTakeDamage}, the method's own
     * check): scripted deaths without attacker (an egg hatching, the Void Wizard's death transition, a portal
     * closing) stay as they are.
     */
    public static int beforeLethal(Mob mob, int health, Attacker attacker, boolean fromNetworkUpdate) {
        if (health > 0 || fromNetworkUpdate || mob == null || attacker == null || !mob.canTakeDamage()) return health;
        String id = aiOf(mob);
        Behaviour b = behaviour(id);
        if (b == null || !mob.isServer() || mob.getHealth() <= 0) return health;
        State s = stateFor(mob);
        if (!acts(mob, s)) return health;
        try {
            return b.beforeLethal(mob, health, s);
        } catch (Throwable t) {
            disable(mob, id, s, t);
            return health;
        }
    }

    /** Exit of Mob.onDeath (server). */
    public static void onDeath(Mob mob) {
        if (mob == null) return;
        String id = aiOf(mob);
        Behaviour b = behaviour(id);
        if (b == null || !mob.isServer()) return;
        State s = stateFor(mob);
        if (!acts(mob, s)) return;
        try {
            b.onDeath(mob, s);
        } catch (Throwable t) {
            disable(mob, id, s, t);
        }
    }

    /** Exit of Mob.getKnockbackModifier, after the stat randomizer; same answer on server and client. */
    public static float knockback(Mob mob, float knockback) {
        if (knockback == 0.0F) return knockback;
        Behaviour b = behaviour(aiOf(mob));
        return b != null && b.stopsKnockback() ? 0.0F : knockback;
    }

    /** Enter of Mob.addDrawablesLoop: the game only hides invisible HumanMobs, so a Shy Ghost of any kind is hidden here. */
    public static boolean hideDrawing(Mob mob, boolean fromMount) {
        Buff shy = ExtraAIBuffs.SHY;
        return !fromMount && shy != null && !mob.isPlayer && mob.buffManager.hasBuff(shy);
    }

    // ===== Helpers for behaviours =====

    /**
     * Mobs (never players, never the mob itself) within range that are on the mob's side: the same {@code isHostile}
     * as the mob, and for a town NPC only non-hostile humans.
     */
    static Stream<Mob> allies(Mob mob, float range) {
        Level level = mob.getLevel();
        if (level == null) return Stream.empty();
        State s = STATES.get(mob);
        boolean npc = s != null && s.npc;
        boolean hostile = mob.isHostile;
        return level.entityManager.streamMobsAndPlayers(mob.x, mob.y, (int) range)
                .filter(m -> m != mob && !m.isPlayer && !m.removed() && m.getHealth() > 0 && m.isHostile == hostile
                        && m.getDistance(mob) <= range && (!npc || (m instanceof HumanMob && !m.isHostile)));
    }

    /** Adds the buff (synced) unless the mob has it with more than half of {@code seconds} left. */
    public static void renewBuff(Mob mob, Buff buff, float seconds) {
        ActiveBuff current = mob.buffManager.getBuff(buff);
        if (current != null && current.getDurationLeft() > seconds * 500.0F) return;
        mob.buffManager.addBuff(new ActiveBuff(buff, mob, seconds, null), true);
    }
}
