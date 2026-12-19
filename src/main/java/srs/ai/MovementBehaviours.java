package srs.ai;

import java.util.Map;
import necesse.engine.registries.BuffRegistry;
import necesse.engine.util.GameRandom;
import necesse.engine.util.GameUtils;
import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import necesse.entity.mobs.buffs.ActiveBuff;
import necesse.entity.mobs.buffs.staticBuffs.Buff;

/**
 * 1.3 - Extra AIs that move the mob. Outside its effect an AI overlays nothing (the original AI moves the mob), and
 * every effect ends as soon as the original AI has no target. Moves go through {@link Moves}: a teleport only lands
 * where the mob fits, a steer only walks toward a point where it fits. Times in AI ticks (20 per second), distances
 * in pixels (32 per tile).
 */
final class MovementBehaviours {

    private MovementBehaviours() {
    }

    static void registerAll(Map<String, Behaviour> into) {
        into.put("quantumhopper", new QuantumHopper());
        into.put("runawaybull", new RunawayBull());
        into.put("strategiccoward", new StrategicCoward());
        into.put("livingboomerang", new LivingBoomerang());
        into.put("slipperydancer", new SlipperyDancer());
        into.put("zigzag", new Zigzag());
        into.put("steadyorbit", new Orbit(80, 128.0F, 128.0F));
        into.put("spiralorbit", new Orbit(100, 192.0F, 32.0F));
        into.put("brainsucker", new BrainSucker());
        into.put("hitandrun", new HitAndRun());
    }

    /**
     * The runtime stops running the mob's movement AI (it doesn't act now, mob AI is off, or the AI threw): the effect
     * ends here, since no tick will end it. The Brain Sucker lets go where the mob fits, a charge loses its DASH.
     */
    static void stop(Mob mob, State s) {
        if (s.isAttached()) BrainSucker.release(mob, s);
        if (s.phase != 0) {
            s.phase = 0;
            endDash(mob);
        }
    }

    private static boolean ready(State s) {
        return s.ticks >= s.cooldownUntil;
    }

    private static boolean alive(Mob mob) {
        return mob != null && !mob.removed() && mob.getHealth() > 0;
    }

    /** A random side, +1 or -1 (runtime randomness, like loot). */
    private static int randomSide() {
        return GameRandom.globalRandom.nextBoolean() ? 1 : -1;
    }

    /** The charge buff for a while; the AI removes it itself when its charge ends. */
    private static void dash(Mob mob, float seconds) {
        Buff dash = ExtraAIBuffs.DASH;
        if (dash != null) mob.buffManager.addBuff(new ActiveBuff(dash, mob, seconds, null), true);
    }

    private static void endDash(Mob mob) {
        Buff dash = ExtraAIBuffs.DASH;
        if (dash != null && mob.buffManager.hasBuff(dash)) mob.buffManager.removeBuff(dash, true);
    }

    /** Steers toward the point {@code distance} away from the mob, on the side opposite to the target. */
    private static void flee(Mob mob, Mob target, State s, float distance) {
        float[] u = Moves.unit(target.x, target.y, mob.x, mob.y);
        Moves.steer(mob, s, mob.x + u[0] * distance, mob.y + u[1] * distance);
    }

    /**
     * Every 120 ticks with a target: teleports 48 px behind it (on the line from the mob through the target), else
     * 32 px; the landing spot must be free and seen from the target in a straight line (never through a wall). If
     * neither fits it tries again 20 ticks later.
     */
    static final class QuantumHopper implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null || !ready(s)) return;
            float[] u = Moves.unit(mob.x, mob.y, target.x, target.y);
            for (float behind : new float[]{48.0F, 32.0F}) {
                float px = target.x + u[0] * behind;
                float py = target.y + u[1] * behind;
                if (Moves.clearLine(mob, target.x, target.y, px, py) && Moves.teleport(mob, px, py)) {
                    s.cooldownUntil = s.ticks + 120;
                    return;
                }
            }
            s.cooldownUntil = s.ticks + 20;
        }
    }

    /** Every 140 ticks with a target: 12 ticks of charge (DASH) toward the point 96 px past the target, fixed at the start. */
    static final class RunawayBull implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (s.phase == 1 && (target == null || s.ticks >= s.phaseUntil)) {
                s.phase = 0;
                endDash(mob);
            }
            if (target == null) return;
            if (s.phase == 0 && ready(s)) {
                float[] u = Moves.unit(mob.x, mob.y, target.x, target.y);
                s.destX = target.x + u[0] * 96.0F;
                s.destY = target.y + u[1] * 96.0F;
                s.phase = 1;
                s.phaseUntil = s.ticks + 12;
                s.cooldownUntil = s.ticks + 140;
                dash(mob, 1.0F);
            }
            if (s.phase == 1) Moves.steer(mob, s, s.destX, s.destY);
        }
    }

    /**
     * Below 30% health with a target, every 400 ticks at most: flees for 80 ticks (toward the point 256 px away from
     * the target), healing 2% of max health every 20 ticks of the flight.
     */
    static final class StrategicCoward implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (s.phase == 1 && (target == null || s.ticks >= s.phaseUntil)) s.phase = 0;
            if (target == null) return;
            if (s.phase == 0 && ready(s) && mob.getHealth() < mob.getMaxHealth() * 0.3F) {
                s.phase = 1;
                s.effectStart = s.ticks;
                s.phaseUntil = s.ticks + 80;
                s.cooldownUntil = s.ticks + 400;
                s.healed = 0;
            }
            if (s.phase != 1) return;
            flee(mob, target, s, 256.0F);
            int elapsed = s.ticks - s.effectStart + 1;
            if (elapsed % 20 == 0 && alive(mob)) {
                // Rounded on the total so far, so 4 heals give 8% of max health, not 4 rounded 2%
                int max = mob.getMaxHealth();
                int total = Math.round(0.02F * max * (elapsed / 20));
                int heal = total - s.healed;
                s.healed = total;
                int health = Math.min(max, mob.getHealth() + heal);
                if (health > mob.getHealth()) mob.setHealth(health);
            }
        }
    }

    /**
     * Every 160 ticks with a target: phase 1 charges (DASH) to the point 128 px past the target until it gets there or
     * for 30 ticks; phase 2 curves back for 20 ticks, steering to a point beside the target that turns 90 degrees
     * around it while closing in from where the mob is to 48 px.
     */
    static final class LivingBoomerang implements Behaviour {
        private static final float ARRIVED = 24.0F;

        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null) {
                if (s.phase != 0) {
                    s.phase = 0;
                    endDash(mob);
                }
                return;
            }
            if (s.phase == 0 && ready(s)) {
                float[] u = Moves.unit(mob.x, mob.y, target.x, target.y);
                s.destX = target.x + u[0] * 128.0F;
                s.destY = target.y + u[1] * 128.0F;
                s.phase = 1;
                s.phaseUntil = s.ticks + 30;
                s.cooldownUntil = s.ticks + 160;
                dash(mob, 2.0F);
            }
            if (s.phase == 1 && (s.ticks >= s.phaseUntil || mob.getDistance(s.destX, s.destY) <= ARRIVED)) {
                endDash(mob);
                s.phase = 2;
                s.effectStart = s.ticks;
                s.phaseUntil = s.ticks + 20;
                s.angle = (float) Math.atan2(mob.y - target.y, mob.x - target.x);
                s.radius = Math.max(48.0F, Math.min(128.0F, mob.getDistance(target)));
                s.side = randomSide();
            }
            if (s.phase == 2 && s.ticks >= s.phaseUntil) s.phase = 0;
            if (s.phase == 1) {
                Moves.steer(mob, s, s.destX, s.destY);
            } else if (s.phase == 2) {
                float p = (s.ticks - s.effectStart + 1) / 20.0F;
                double a = s.angle + s.side * (Math.PI / 2.0) * p;
                float r = s.radius + (48.0F - s.radius) * p;
                Moves.steer(mob, s, target.x + (float) Math.cos(a) * r, target.y + (float) Math.sin(a) * r);
            }
        }
    }

    /**
     * Taking a hit, every 40 ticks at most: jumps 48 px sideways from the attacker (random side, else the other), only
     * to a free spot reached in a straight line.
     */
    static final class SlipperyDancer implements Behaviour {
        @Override
        public void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
            if (!ready(s) || !alive(mob) || attacker == null) return;
            Mob owner = attacker.getAttackOwner();
            if (owner == null || owner == mob) return;
            float[] u = Moves.unit(owner.x, owner.y, mob.x, mob.y);
            int side = randomSide();
            for (int i = 0; i < 2; i++, side = -side) {
                float px = mob.x - u[1] * side * 48.0F;
                float py = mob.y + u[0] * side * 48.0F;
                if (Moves.clearLine(mob, mob.x, mob.y, px, py) && Moves.teleport(mob, px, py)) {
                    s.cooldownUntil = s.ticks + 40;
                    return;
                }
            }
        }
    }

    /**
     * Closing in on a target (between 64 and 320 px): steers to the target shifted 48 px sideways, switching side every
     * 10 ticks. Closer than 64 px the original AI finishes the approach (and attacks).
     */
    static final class Zigzag implements Behaviour {
        @Override
        public void tick(Mob mob, Mob target, State s) {
            float d = target == null ? 0 : mob.getDistance(target);
            if (target == null || d >= 320.0F || d < 64.0F) {
                s.phase = 0;
                return;
            }
            if (s.phase == 0) {
                s.phase = 1;
                s.side = randomSide();
                s.phaseUntil = s.ticks + 10;
            } else if (s.ticks >= s.phaseUntil) {
                s.side = -s.side;
                s.phaseUntil = s.ticks + 10;
            }
            float[] u = Moves.unit(mob.x, mob.y, target.x, target.y);
            Moves.steer(mob, s, target.x - u[1] * s.side * 48.0F, target.y + u[0] * s.side * 48.0F);
        }
    }

    /**
     * Steady and Spiral Orbit: with a target within 192 px, circles it for {@code orbitTicks} (steering to the point of
     * the circle 0.35 rad ahead of the mob, the radius going from {@code fromRadius} to {@code toRadius}), then leaves
     * 60 ticks to the original AI; repeats.
     */
    static final class Orbit implements Behaviour {
        private static final int PAUSE = 60;
        private static final float RANGE = 192.0F;
        private static final double AHEAD = 0.35;
        private final int orbitTicks;
        private final float fromRadius;
        private final float toRadius;

        Orbit(int orbitTicks, float fromRadius, float toRadius) {
            this.orbitTicks = orbitTicks;
            this.fromRadius = fromRadius;
            this.toRadius = toRadius;
        }

        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (target == null) {
                s.phase = 0;
                return;
            }
            if (s.phase == 1 && s.ticks >= s.phaseUntil) {
                s.phase = 2;
                s.phaseUntil = s.ticks + PAUSE;
            }
            if (s.phase == 2 && s.ticks >= s.phaseUntil) s.phase = 0;
            if (s.phase == 0 && mob.getDistance(target) < RANGE) {
                s.phase = 1;
                s.effectStart = s.ticks;
                s.phaseUntil = s.ticks + orbitTicks;
                s.side = randomSide();
            }
            if (s.phase != 1) return;
            int elapsed = s.ticks - s.effectStart;
            float r = fromRadius + (toRadius - fromRadius) * elapsed / Math.max(1, orbitTicks - 1);
            double a = Math.atan2(mob.y - target.y, mob.x - target.x) + s.side * AHEAD;
            Moves.steer(mob, s, target.x + (float) Math.cos(a) * r, target.y + (float) Math.sin(a) * r);
        }
    }

    /**
     * Within 48 px of its target, every 120 ticks at most: attaches to it. While attached it is put on the target
     * every tick (8 px above, ignoring collision; the position reaches clients by a movement packet each tick) and
     * every 10 ticks it hits the target for 25% of its base damage and slows it for 1 s, only if the game would let it
     * hit the target. It lets go after 80 ticks, after taking 20% of its max health while attached, or when the
     * target is gone or another, or when the runtime stops running the AI ({@link #stop}); letting go where it
     * doesn't fit puts it where it fits ({@link #release}).
     */
    static final class BrainSucker implements Behaviour {
        private static final int ATTACHED_TICKS = 80;

        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (s.isAttached()) {
                Mob attached = s.attached();
                if (attached == null || target != attached || !alive(attached) || s.ticks >= s.phaseUntil) {
                    release(mob, s);
                    return;
                }
                hold(mob, attached, s);
                return;
            }
            if (Moves.free(mob, mob.x, mob.y)) {
                s.anchorX = mob.x;
                s.anchorY = mob.y;
                s.hasAnchor = true;
            }
            if (target == null || !ready(s) || mob.getDistance(target) >= 48.0F) return;
            if (!target.canBeTargeted(mob, GameUtils.getAttackerClient(mob))) return;
            s.setAttached(target);
            s.effectStart = s.ticks;
            s.phaseUntil = s.ticks + ATTACHED_TICKS;
            s.takenAttached = 0;
            hold(mob, target, s);
        }

        private static void hold(Mob mob, Mob target, State s) {
            mob.setPos(target.x, target.y - 8.0F, false);
            mob.stopMoving();
            mob.dx = 0.0F;
            mob.dy = 0.0F;
            mob.sendMovementPacket(false);
            if ((s.ticks - s.effectStart) % 10 != 0) return;
            if (!target.canBeTargeted(mob, GameUtils.getAttackerClient(mob))) return;
            target.buffManager.addBuff(new ActiveBuff(BuffRegistry.Debuffs.GENERIC_ICE_SLOW, target, 1.0F, mob), true);
            if (target.canBeHit(mob)) target.isServerHit(new GameDamage(0.25F * ExtraAIRuntime.baseDamage(mob)), 0.0F, 0.0F, 0.0F, mob);
        }

        @Override
        public void onTaken(Mob mob, Attacker attacker, MobWasHitEvent e, State s) {
            if (!s.isAttached()) return;
            s.takenAttached += Math.max(0, e.damage);
            if (s.takenAttached >= 0.2F * mob.getMaxHealth()) release(mob, s);
        }

        /**
         * Lets go. It may not fit where it is (it sat on the target): back to where it last fit before attaching, else
         * to the nearest block within 4 tiles where it fits; only if there is none does it stay put.
         */
        static void release(Mob mob, State s) {
            s.setAttached(null);
            s.cooldownUntil = s.ticks + 120;
            if (mob.removed()) return;
            if (!Moves.free(mob, mob.x, mob.y)) {
                if (s.hasAnchor && Moves.teleport(mob, s.anchorX, s.anchorY)) return;
                float[] p = Moves.nearestFree(mob, mob.x, mob.y, 4);
                if (p != null && Moves.teleport(mob, p[0], p[1])) return;
            }
            mob.sendMovementPacket(true);
        }
    }

    /** After hitting its target: runs away from it for 40 ticks (toward the point 192 px away), then comes back. */
    static final class HitAndRun implements Behaviour {
        @Override
        public void onDealt(Mob mob, Mob victim, MobWasHitEvent e, State s) {
            if (s.phase == 1 || !alive(mob)) return;
            s.phase = 1;
            s.phaseUntil = s.ticks + 1 + 40;
        }

        @Override
        public void tick(Mob mob, Mob target, State s) {
            if (s.phase != 1) return;
            if (target == null || s.ticks >= s.phaseUntil) {
                s.phase = 0;
                return;
            }
            flee(mob, target, s, 192.0F);
        }
    }
}
