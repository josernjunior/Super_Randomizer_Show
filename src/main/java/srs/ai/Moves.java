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
        for (int i = 4; i >= 1; i--) {
            float t = i / 4.0F;
            float px = mob.x + (x - mob.x) * t;
            float py = mob.y + (y - mob.y) * t;
            if (free(mob, px, py)) {
                mob.setMovement(new MobMovementLevelPos(px, py));
                return true;
            }
        }
        return false;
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
