package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.network.server.Server;
import necesse.entity.objectEntity.LadderDownObjectEntity;
import necesse.level.maps.Level;
import net.bytebuddy.asm.Advice;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19: after the game places the matching ladder on the other level, clears what the world generation put
 * around it, so the player never arrives boxed in.
 */
@ModMethodPatch(target = LadderDownObjectEntity.class, name = "clearAndPlaceLadder",
        arguments = {Server.class, Level.class, int.class, int.class, int.class, boolean.class})
public class LadderClearAndPlacePatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.Argument(0) Server server, @Advice.Argument(1) Level level,
                       @Advice.Argument(2) int tileX, @Advice.Argument(3) int tileY) {
        WorldGenRandomizer.clearArrival(server, level, tileX, tileY);
    }

}
