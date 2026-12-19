package srs.ai;

import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;

/**
 * 1.3 - Extra AIs: one extra behavior, shared by every mob that has it (per mob data lives in {@link State}). Every
 * method runs on the server only, except {@link #stopsKnockback()}, which both sides ask. {@link ExtraAIRuntime}
 * calls them inside a try/catch: one that throws turns the extra AI off for that mob.
 */
public interface Behaviour {

    /** Every AI tick, after the original AI. {@code target} is the original AI's combat target, or null. */
    default void tick(Mob mob, Mob target, State s) {
    }

    /** The mob (as the attack's owner) hit {@code victim} and the hit was not prevented. */
    default void onDealt(Mob mob, Mob victim, MobWasHitEvent e, State s) {
    }

    /** The mob was hit and the hit was not prevented. */
    default void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
    }

    default void onDeath(Mob mob, State s) {
    }

    /** The health about to be set is lethal ({@code health <= 0 < current}); returns the health to set instead. */
    default int beforeLethal(Mob mob, int health, State s) {
        return health;
    }

    /** True makes the mob's knockback modifier 0 (server and client: it only depends on the type's AI). */
    default boolean stopsKnockback() {
        return false;
    }
}
