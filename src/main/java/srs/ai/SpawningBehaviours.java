package srs.ai;

import java.util.Map;
import necesse.engine.registries.ProjectileRegistry;
import necesse.engine.util.GameRandom;
import necesse.entity.levelEvent.explosionEvent.ExplosiveModifierExplosionLevelEvent;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.projectile.Projectile;
import necesse.level.maps.Level;

/**
 * 1.3 - Extra AIs that create projectiles, level events or help allies. Times in AI ticks (20 per second); every
 * projectile, explosion and fire has the mob as its owner, so the game decides who can be hit (never a player or a
 * settler for a town NPC).
 */
final class SpawningBehaviours {

    private SpawningBehaviours() {
    }

    static void registerAll(Map<String, Behaviour> into) {
        into.put("pebbleshower", new PebbleShower());
        into.put("furiousfan", new FuriousFan());
        into.put("shortfuse", new ShortFuse());
        into.put("nurseoncall", new NurseOnCall());
        into.put("warcry", new WarCry());
        into.put("blazingtrail", new BlazingTrail());
    }

    private static boolean ready(State s) {
        return s.ticks >= s.cooldownUntil;
    }

    /** A "stone" projectile of the mob's, aimed {@code degrees} off the line to the target. */
    private static void throwStone(Mob mob, Mob target, float degrees, float damage) {
        Level level = mob.getLevel();
        if (level == null) return;
        float dx = target.x - mob.x;
        float dy = target.y - mob.y;
        if (dx == 0.0F && dy == 0.0F) dx = 1.0F;
        double a = Math.toRadians(degrees);
        float cos = (float) Math.cos(a);
        float sin = (float) Math.sin(a);
        float tx = mob.x + dx * cos - dy * sin;
        float ty = mob.y + dx * sin + dy * cos;
        Projectile p = ProjectileRegistry.getProjectile("stone", level, mob.x, mob.y, tx, ty, 100.0F, 480, new GameDamage(damage), 0, mob);
        if (p != null) level.entityManager.projectiles.add(p);
    }

    /** Every 3 s with a target: a stone. */
    static final class PebbleShower implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null || !ready(s)) return;
            s.cooldownUntil = s.ticks + 60;
            throwStone(mob, target, 0.0F, 0.5F * ExtraAIRuntime.baseDamage(mob));
        }
    }

    /** Every 5 s with a target: 3 stones, 15 degrees apart. */
    static final class FuriousFan implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null || !ready(s)) return;
            s.cooldownUntil = s.ticks + 100;
            float damage = 0.4F * ExtraAIRuntime.baseDamage(mob);
            for (int angle = -15; angle <= 15; angle += 15) throwStone(mob, target, angle, damage);
        }
    }

    /** On death: an explosion that hurts what the game lets the mob hurt, never the mob, never objects or tiles. */
    static final class ShortFuse implements Behaviour {
        @Override
        public void onDeath(Mob mob, State s) {
            Level level = mob.getLevel();
            if (level == null) return;
            ExplosiveModifierExplosionLevelEvent event = new ExplosiveModifierExplosionLevelEvent(mob.x, mob.y, 96,
                    new GameDamage(ExtraAIRuntime.baseDamage(mob)), false, 0.0F, mob);
            event.hitsOwner = false;
            level.entityManager.events.add(event);
        }
    }

    /** Every 5 s with a target: allies within 5 blocks heal 10% of their max health. */
    static final class NurseOnCall implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null || !ready(s)) return;
            s.cooldownUntil = s.ticks + 100;
            ExtraAIRuntime.allies(mob, 160.0F).forEach(ally -> {
                int max = ally.getMaxHealth();
                ally.setHealth(Math.min(max, ally.getHealth() + Math.round(0.1F * max)));
            });
        }
    }

    /** On entering combat and every 15 s in it: allies within 6 blocks get +30% speed for 6 s. */
    static final class WarCry implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null) {
                s.phase = 0;
                return;
            }
            boolean entering = s.phase == 0;
            if (!entering && !ready(s)) return;
            s.phase = 1;
            s.cooldownUntil = s.ticks + 300;
            if (ExtraAIBuffs.WAR_CRY == null) return;
            ExtraAIRuntime.allies(mob, 192.0F).forEach(ally -> ExtraAIRuntime.renewBuff(ally, ExtraAIBuffs.WAR_CRY, 6.0F));
        }
    }

    /** While moving in combat: a fire patch under the mob every half second. */
    static final class BlazingTrail implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null || !ready(s) || Math.abs(mob.dx) + Math.abs(mob.dy) <= 0.1F) return;
            Level level = mob.getLevel();
            if (level == null) return;
            s.cooldownUntil = s.ticks + 10;
            level.entityManager.events.add(new ExtraAIGroundFireEvent(mob, (int) mob.x, (int) mob.y, GameRandom.globalRandom,
                    new GameDamage(0.25F * ExtraAIRuntime.baseDamage(mob))));
        }
    }
}
