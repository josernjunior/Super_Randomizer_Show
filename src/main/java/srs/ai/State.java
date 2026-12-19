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

    // Movement AIs (task 5)
    /** The fixed destination of the current charge (Runaway Bull, Living Boomerang), in pixels. */
    public float destX;
    public float destY;
    /** The tick the current movement effect (or its phase) started. */
    public int effectStart;
    /** The side (+1 or -1) of the current zigzag, orbit or arc. */
    public int side;
    /** The angle (radians, around the target) and radius (pixels) the Living Boomerang's arc starts from. */
    public float angle;
    public float radius;
    /** Health already given back during the current Strategic Coward flight. */
    public int healed;
    /** Brain Sucker: the last position where the mob was free before it attached. */
    public float anchorX;
    public float anchorY;
    public boolean hasAnchor;
    /** Brain Sucker: damage taken while attached. */
    public int takenAttached;
    /** The last tick a movement AI steered the mob ({@link Moves#steer(Mob, State, float, float)}), and where to. */
    int overlayTick = -10;
    float steerX;
    float steerY;
    /** The tick the current steered destination was picked. */
    int steerPicked;
    /** This tick's steer only put back the destination of the previous tick: its movement packet can be dropped. */
    boolean steerReused;
    /** A movement packet was already due when the original AI started this tick (it is never dropped). */
    boolean packetBefore = true;
    /** Brain Sucker: the mob it is attached to (weak, like {@link #lastTarget}). */
    private WeakReference<Mob> attached;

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

    /** Brain Sucker: the mob it is attached to, or null. */
    public Mob attached() {
        WeakReference<Mob> ref = attached;
        return ref == null ? null : ref.get();
    }

    /** Whether the Brain Sucker is attached (its target may already be collected). */
    public boolean isAttached() {
        return attached != null;
    }

    public void setAttached(Mob target) {
        attached = target == null ? null : new WeakReference<Mob>(target);
    }
}
