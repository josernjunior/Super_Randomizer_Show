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
 * <p>
 * Unlike the Phoenix Feather's fire it never runs without its owner ({@code allowNullOwner = false}): an ownerless
 * event hits anyone, and a client that can't find the NPC would hit its own player with it.
 * {@code MobAbilityLevelEvent.init} then ends it (with the game's own warning, like any owned event).
 */
public class ExtraAIGroundFireEvent extends PhoenixFeatherGroundFireEvent {

    public static final String ID = "srsaigroundfire";
    /** Ticks it lasts (50 ms each): 3 seconds. */
    private static final int LIFETIME = 60;

    /** Used by the registry and when read from a packet. */
    public ExtraAIGroundFireEvent() {
        this.allowNullOwner = false;
    }

    public ExtraAIGroundFireEvent(Mob owner, int x, int y, GameRandom uniqueIDRandom, GameDamage damage) {
        super(owner, x, y, uniqueIDRandom, damage);
        this.allowNullOwner = false;
    }

    @Override
    public void init() {
        super.init();
        // Without an owner super.init already ended it, but the Phoenix Feather's init adds its particle after that
        if (owner == null) over();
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
