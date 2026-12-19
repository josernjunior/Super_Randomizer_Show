package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.level.maps.biomes.dungeon.DungeonLevel;
import net.bytebuddy.asm.Advice;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19, stage 2: rewrites a new Dungeon right after the game generated it (only the constructor that generates
 * calls generateLevel; a saved Dungeon is loaded without it). DungeonArenaLevel overrides generateLevel without calling
 * super, and processLevel leaves it alone anyway. No onThrowable: a generation that threw is left as it is.
 */
@ModMethodPatch(target = DungeonLevel.class, name = "generateLevel", arguments = {})
public class DungeonLevelGenerateLevelPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This DungeonLevel level) {
        WorldGenRandomizer.processLevel(level);
    }

}
