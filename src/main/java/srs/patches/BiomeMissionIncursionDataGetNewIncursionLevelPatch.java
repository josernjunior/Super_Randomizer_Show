package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.network.server.Server;
import necesse.engine.util.LevelIdentifier;
import necesse.engine.world.WorldEntity;
import necesse.entity.objectEntity.FallenAltarObjectEntity;
import necesse.level.maps.IncursionLevel;
import necesse.level.maps.incursion.AltarData;
import necesse.level.maps.incursion.BiomeMissionIncursionData;
import net.bytebuddy.asm.Advice;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19, stage 3: rewrites a new incursion right after its biome generated it. The 4 missions override this method
 * and call super first, then make the level a server level and add their event (the extraction count), so they all see
 * the drawn level. Only the altar's first entry generates the level (a saved one is loaded). No onThrowable: a
 * generation that threw is left as it is.
 */
@ModMethodPatch(target = BiomeMissionIncursionData.class, name = "getNewIncursionLevel",
        arguments = {FallenAltarObjectEntity.class, LevelIdentifier.class, Server.class, WorldEntity.class, AltarData.class})
public class BiomeMissionIncursionDataGetNewIncursionLevelPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.Return IncursionLevel level, @Advice.Argument(4) AltarData altarData) {
        WorldGenRandomizer.processIncursion(level, altarData);
    }

}
