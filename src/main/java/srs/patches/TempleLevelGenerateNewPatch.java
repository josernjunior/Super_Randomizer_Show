package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.util.LevelIdentifier;
import necesse.engine.world.WorldEntity;
import necesse.level.maps.Level;
import necesse.level.maps.biomes.temple.TempleLevel;
import net.bytebuddy.asm.Advice;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19, stage 2: rewrites a new Temple right after the game generated it and placed its exit. Only new Temples
 * go through generateNew (the arena has its own constructor; a saved Temple is loaded without it). No onThrowable: a
 * generation that threw is left as it is.
 */
@ModMethodPatch(target = TempleLevel.class, name = "generateNew", arguments = {LevelIdentifier.class, WorldEntity.class})
public class TempleLevelGenerateNewPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.Return Level level) {
        WorldGenRandomizer.processLevel(level);
    }

}
