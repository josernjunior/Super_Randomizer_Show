package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.world.WorldEntity;
import necesse.level.maps.regionSystem.Region;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: marks where the presets of a new region start. It does nothing yet: allbiomes records the
 * terrain, and the identity context for cave chest rooms and ruins will be switched on here.
 */
@ModMethodPatch(target = WorldEntity.class, name = "runPresetGenerationInRegion", arguments = {int.class, Region.class, int.class})
public class WorldEntityRunPresetGenerationPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.Argument(1) Region region) {
        BiomeSwap.presetsStarting(region);
    }

}
