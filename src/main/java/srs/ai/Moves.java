package srs.ai;

import necesse.engine.util.GameMath;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.mobMovement.MobMovementLevelPos;
import necesse.level.maps.Level;

/**
 * 1.3 - Extra AIs: the safe moves the movement AIs use. A mob is only put (teleport) or sent (steer) where it fits:
 * no level collision for its own collision box, no liquid, inside the level. Positions in pixels.
 */
public final class Moves {

    /** Step of the straight line checks, in pixels (a quarter of a tile). */
    private static final float LINE_STEP = 8.0F;

    private Moves() {
    }

    /** The mob would stand at (x, y) without colliding with the level, out of liquid and inside the level. */
    public static boolean free(Mob mob, float x, float y) {
        Level level = mob.getLevel();
        if (level == null) return false;
        int tileX = GameMath.getTileCoordinate(x);
        int tileY = GameMath.getTileCoordinate(y);
        if (!level.isTileWithinBounds(tileX, tileY)) return false;
        if (level.isLiquidTile(tileX, tileY)) return false;
        return !mob.collidesWith(level, (int) x, (int) y);
    }

    /** Every point of the straight line from (x0, y0) to (x1, y1), each {@link #LINE_STEP} pixels, is {@link #free}. */
    public static boolean clearLine(Mob mob, float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy) / LINE_STEP);
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            if (!free(mob, x0 + dx * t, y0 + dy * t)) return false;
        }
        return true;
    }

    /** Puts the mob at (x, y) only if it is {@link #free} there; the position reaches clients directly. */
    public static boolean teleport(Mob mob, float x, float y) {
        if (!free(mob, x, y)) return false;
        mob.setPos(x, y, true);
        mob.sendMovementPacket(true);
        return true;
    }

    /**
     * Overlays the original AI's movement for this tick: the mob walks toward (x, y), the game's own movement keeping
     * it out of walls. A destination where the mob doesn't fit (wall, liquid, outside the level) is pulled back
     * toward the mob (3/4, 1/2, 1/4 of the way); if none fits, nothing is overlaid. Returns whether it steered.
     */
    public static boolean steer(Mob mob, float x, float y) {
        float[] p = fit(mob, x, y);
        if (p == null) return false;
        mob.setMovement(new MobMovementLevelPos(p[0], p[1]));
        return true;
    }

    /** Ticks a steered destination is kept while the new one stays within {@link #RESTEER_DISTANCE}. */
    static final int RESTEER_TICKS = 4;
    static final float RESTEER_DISTANCE = 16.0F;

    /**
     * {@link #steer} for the movement AIs, which steer every tick: the destination of the last tick is kept (applied
     * again with the same coordinates) unless the new one is more than {@link #RESTEER_DISTANCE} px away from it or it
     * was picked {@link #RESTEER_TICKS} ticks ago. The original AI rewrites the movement every tick, so every overlay
     * flags a movement packet; {@link ExtraAIRuntime} drops the packet of a tick that only put back the same
     * destination ({@link State#steerReused}), so a long effect sends one about every 4 ticks instead of every tick.
     */
    static boolean steer(Mob mob, State s, float x, float y) {
        float[] p = fit(mob, x, y);
        if (p == null) return false;
        boolean continuing = s.overlayTick == s.ticks - 1;
        boolean keep = continuing && s.ticks - s.steerPicked < RESTEER_TICKS && distance(p[0], p[1], s.steerX, s.steerY) <= RESTEER_DISTANCE;
        if (!keep) {
            s.steerReused = continuing && p[0] == s.steerX && p[1] == s.steerY;
            s.steerX = p[0];
            s.steerY = p[1];
            s.steerPicked = s.ticks;
        } else {
            s.steerReused = true;
        }
        s.overlayTick = s.ticks;
        mob.setMovement(new MobMovementLevelPos(s.steerX, s.steerY));
        return true;
    }

    /** The destination, or the first point toward the mob (3/4, 1/2, 1/4 of the way) where it fits; null if none. */
    private static float[] fit(Mob mob, float x, float y) {
        for (int i = 4; i >= 1; i--) {
            float t = i / 4.0F;
            float px = mob.x + (x - mob.x) * t;
            float py = mob.y + (y - mob.y) * t;
            if (free(mob, px, py)) return new float[]{px, py};
        }
        return null;
    }

    /**
     * The centre of the nearest block (rings of up to {@code maxTiles} around the point, closest first) where the mob
     * is {@link #free}, or null.
     */
    static float[] nearestFree(Mob mob, float x, float y, int maxTiles) {
        int cx = GameMath.getTileCoordinate(x);
        int cy = GameMath.getTileCoordinate(y);
        for (int r = 0; r <= maxTiles; r++) {
            float[] best = null;
            float bestDistance = Float.MAX_VALUE;
            for (int tx = cx - r; tx <= cx + r; tx++) {
                for (int ty = cy - r; ty <= cy + r; ty++) {
                    if (Math.max(Math.abs(tx - cx), Math.abs(ty - cy)) != r) continue;
                    float px = tx * 32 + 16;
                    float py = ty * 32 + 16;
                    float d = distance(x, y, px, py);
                    if (d < bestDistance && free(mob, px, py)) {
                        best = new float[]{px, py};
                        bestDistance = d;
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** Distance between two points. */
    static float distance(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /** The unit vector from (x0, y0) to (x1, y1); (1, 0) when they are the same point. */
    static float[] unit(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.001F) return new float[]{1.0F, 0.0F};
        return new float[]{dx / length, dy / length};
    }
}
