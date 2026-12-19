package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.world.WorldEntity;
import necesse.level.maps.regionSystem.Region;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: the region being generated gets its identities before its presets run (cave chest rooms and
 * ruins pick their room by the recorded biome), so they never depend on the order regions are generated in.
 */
@ModMethodPatch(target = WorldEntity.class, name = "runPresetGenerationInRegion", arguments = {int.class, Region.class, int.class})
public class WorldEntityRunPresetGenerationPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.Argument(1) Region region) {
        BiomeSwap.presetsStarting(region);
    }

}
