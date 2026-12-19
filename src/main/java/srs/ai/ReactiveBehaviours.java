package srs.ai;

import java.util.Map;
import necesse.engine.registries.BuffRegistry;
import necesse.engine.registries.DamageTypeRegistry;
import necesse.engine.util.GameUtils;
import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import necesse.entity.mobs.buffs.ActiveBuff;
import necesse.entity.mobs.buffs.staticBuffs.Buff;

/**
 * 1.3 - Extra AIs that neither move the mob nor create entities: buffs, health and hits. Times in AI ticks (20 per
 * second); buff durations in seconds.
 */
final class ReactiveBehaviours {

    private ReactiveBehaviours() {
    }

    static void registerAll(Map<String, Behaviour> into) {
        into.put("stoneskin", new Stoneskin());
        into.put("lastgasp", new LastGasp());
        into.put("littlevampire", new LittleVampire());
        into.put("chillingtouch", new ChillingTouch());
        into.put("shyghost", new ShyGhost());
        into.put("hyperactive", new Hyperactive());
        into.put("porcupine", new Porcupine());
        into.put("stubbornmule", new StubbornMule());
        into.put("ninelives", new NineLives());
    }

    static final float LAST_GASP_HEALTH = 0.5F;
    static final float LAST_GASP_DAMAGE = 1.3F;

    private static boolean alive(Mob mob) {
        return mob != null && !mob.removed() && mob.getHealth() > 0;
    }

    private static boolean ready(State s) {
        return s.ticks >= s.cooldownUntil;
    }

    /** Damage multiplier for the hits of a mob with this AI (Last Gasp below half health). */
    static float outgoingMultiplier(String id, Mob owner) {
        if ("lastgasp".equals(id) && owner.getHealth() < owner.getMaxHealth() * LAST_GASP_HEALTH) return LAST_GASP_DAMAGE;
        return 1.0F;
    }

    /** Nine Lives, after the lethal hit that left the mob at 1 health: heals 30% of max health and 1 s invulnerable. */
    static void revive(Mob mob, State s) {
        s.pendingRevive = false;
        if (mob.removed()) return;
        int max = mob.getMaxHealth();
        mob.setHealth(Math.min(max, 1 + Math.round(0.3F * max)));
        mob.buffManager.addBuff(new ActiveBuff(BuffRegistry.INVULNERABLE_ACTIVE, mob, 1.0F, null), true);
    }

    /** Taking a hit: vanilla Greater Resistance (+32 armor) for 3 s; every 8 s at most. */
    static final class Stoneskin implements Behaviour {
        @Override
        public void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
            if (!ready(s) || !alive(mob)) return;
            Buff resistance = BuffRegistry.getBuff("greaterresistancepotion");
            if (resistance == null) return;
            s.cooldownUntil = s.ticks + 160;
            mob.buffManager.addBuff(new ActiveBuff(resistance, mob, 3.0F, null), true);
        }
    }

    /**
     * Below half health: +40% speed (buff, only while fighting, so a hurt NPC out of combat stays as it was) and +30%
     * damage on its hits ({@link #outgoingMultiplier}).
     */
    static final class LastGasp implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target != null && mob.getHealth() < mob.getMaxHealth() * LAST_GASP_HEALTH) {
                ExtraAIRuntime.renewBuff(mob, ExtraAIBuffs.LAST_GASP, 1.0F);
            }
        }
    }

    /** Heals 30% of the damage it deals. */
    static final class LittleVampire implements Behaviour {
        @Override
        public void onDealt(Mob mob, Mob victim, MobWasHitEvent e, State s) {
            if (e.damage <= 0 || !alive(mob)) return;
            int health = Math.min(mob.getMaxHealth(), mob.getHealth() + Math.round(0.3F * e.damage));
            if (health > mob.getHealth()) mob.setHealth(health);
        }
    }

    /** Its hits slow the victim (vanilla ice slow) for 2 s. */
    static final class ChillingTouch implements Behaviour {
        @Override
        public void onDealt(Mob mob, Mob victim, MobWasHitEvent e, State s) {
            if (victim == null || victim.removed()) return;
            victim.buffManager.addBuff(new ActiveBuff(BuffRegistry.Debuffs.GENERIC_ICE_SLOW, victim, 2.0F, mob), true);
        }
    }

    /** Taking a hit: invisible and untargetable for 1.5 s; every 6 s at most. */
    static final class ShyGhost implements Behaviour {
        @Override
        public void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
            if (!ready(s) || !alive(mob)) return;
            s.cooldownUntil = s.ticks + 120;
            // Forced update: untargetable right away, not at the next buff update
            mob.buffManager.addBuff(new ActiveBuff(ExtraAIBuffs.SHY, mob, 1.5F, null), true, false, true);
        }
    }

    /** +50% speed while fighting. */
    static final class Hyperactive implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target != null) ExtraAIRuntime.renewBuff(mob, ExtraAIBuffs.HASTE, 1.0F);
        }
    }

    /**
     * Hits back 25% of the melee damage it takes (contact or melee damage type), as true damage, only when the game
     * would let the mob hit the attacker: {@link #canHitBack}. So a town NPC never hurts its player or a friendly
     * settler this way.
     */
    static final class Porcupine implements Behaviour {
        @Override
        public void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
            if (attacker == null || e.damage <= 0) return;
            if (!(attacker instanceof Mob) && e.damageType != DamageTypeRegistry.MELEE) return;
            Mob owner = attacker.getAttackOwner();
            if (owner == null || owner == mob || !alive(owner) || !canHitBack(mob, owner)) return;
            ExtraAIRuntime.hitBack(mob, owner, new GameDamage(DamageTypeRegistry.TRUE, 0.25F * e.damage));
        }
    }

    /**
     * The game's own rule for whether {@code mob} may hit {@code victim}: the target filter every area attack and
     * projectile uses ({@code GameUtils.streamTargets}: {@code canBeTargeted} with the attacker's client, which checks
     * team, friendly settlers and owner, same place, PvP) and the hit check ({@code canBeHit}: can take damage, not on
     * hit cooldown). {@code canBeHit} alone only checks damage and cooldown, not sides.
     */
    static boolean canHitBack(Mob mob, Mob victim) {
        return victim.canBeTargeted(mob, GameUtils.getAttackerClient(mob)) && victim.canBeHit(mob);
    }

    /** Takes no knockback. */
    static final class StubbornMule implements Behaviour {
        @Override
        public boolean stopsKnockback() {
            return true;
        }
    }

    /** Once per mob: the lethal hit leaves it at 1 health; {@link #revive} follows right after the hit. */
    static final class NineLives implements Behaviour {
        @Override
        public int beforeLethal(Mob mob, int health, State s) {
            if (s.used) return health;
            s.used = true;
            s.pendingRevive = true;
            return 1;
        }
    }
}
