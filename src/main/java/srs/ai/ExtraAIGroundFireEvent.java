package srs.ai;

import necesse.engine.util.GameRandom;
import necesse.entity.levelEvent.mobAbilityLevelEvent.PhoenixFeatherGroundFireEvent;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.level.maps.LevelObjectHit;

/**
 * 1.3 - Extra AIs (Blazing Trail): the Phoenix Feather's fire patch, 3 seconds long and harmless to objects. Who it
 * hits is the game's own rule for an event with an owner ({@code canBeTargeted} from the owner's side, in
 * {@code GameUtils.streamTargets}), so a town NPC's fire never hurts a player or another settler. Registered in
 * {@code init} on server and client, whatever the settings.
 */
public class ExtraAIGroundFireEvent extends PhoenixFeatherGroundFireEvent {

    public static final String ID = "srsaigroundfire";
    /** Ticks it lasts (50 ms each): 3 seconds. */
    private static final int LIFETIME = 60;

    /** Used by the registry and when read from a packet. */
    public ExtraAIGroundFireEvent() {
    }

    public ExtraAIGroundFireEvent(Mob owner, int x, int y, GameRandom uniqueIDRandom, GameDamage damage) {
        super(owner, x, y, uniqueIDRandom, damage);
    }

    @Override
    public void hitObject(LevelObjectHit hit) {
        // The Phoenix Feather's fire attacks objects through; this one never touches them
    }

    @Override
    public void serverTick() {
        if (tickCounter >= LIFETIME) over();
        else super.serverTick();
    }

    @Override
    public void clientTick() {
        if (tickCounter >= LIFETIME) over();
        else super.clientTick();
    }
}
