package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.level.maps.SurfaceLevel;
import necesse.level.maps.regionSystem.Region;
import net.bytebuddy.asm.Advice;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19: rewrites a new SurfaceLevel region right after the game generated it, presets included. No onThrowable:
 * a region whose generation threw is filled with water by the game and left alone.
 */
@ModMethodPatch(target = SurfaceLevel.class, name = "generateRegion", arguments = {Region.class})
public class SurfaceLevelGenerateRegionPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This SurfaceLevel level, @Advice.Argument(0) Region region) {
        WorldGenRandomizer.process(level, region);
    }

}
