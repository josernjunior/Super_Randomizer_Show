package srs.ai;

import java.lang.ref.WeakReference;
import necesse.entity.mobs.Mob;

/**
 * 1.3 - Extra AIs: what one mob's extra AI remembers, in memory only (never saved). Time is counted in AI ticks
 * ({@code ticks}, 20 per second, one per call of the hook), never in world time, so the self test is deterministic.
 */
public final class State {

    /** AI ticks seen by this mob's extra AI. */
    public int ticks;
    /** The AI can act again once {@code ticks >= cooldownUntil}. */
    public int cooldownUntil;
    /** The current phase lasts while {@code ticks < phaseUntil}. */
    public int phaseUntil;
    public int phase;
    /**
     * Weak: states are values of a WeakHashMap keyed by mob, so a strong Mob here (two mobs fighting each other)
     * would keep both keys, and their levels, reachable forever. Any Mob a State holds must be weak.
     */
    private WeakReference<Mob> lastTarget;
    public boolean inCombat;
    /** A once per mob effect (Nine Lives) was spent. */
    public boolean used;
    /** The extra AI threw: it does nothing more for this mob. */
    public boolean disabled;

    // Nine Lives: the lethal hit was turned into 1 health; the revive is applied right after the hit
    public boolean pendingRevive;

    /** The AI {@link ExtraAIRuntime#force} gave this mob (self test), or null for the type's own. */
    String forced;
    /** The mob's type gets its AI as a town NPC: it only acts while not hostile. */
    boolean npc;

    /** The target of the last AI tick, or null (none, or already collected). */
    public Mob lastTarget() {
        WeakReference<Mob> ref = lastTarget;
        return ref == null ? null : ref.get();
    }

    public void setLastTarget(Mob target) {
        lastTarget = target == null ? null : new WeakReference<Mob>(target);
    }
}
