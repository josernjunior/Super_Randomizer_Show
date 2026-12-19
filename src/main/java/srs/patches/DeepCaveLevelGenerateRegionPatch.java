package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.level.maps.DeepCaveLevel;
import necesse.level.maps.regionSystem.Region;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;
import srs.random.WorldGenRandomizer;

/**
 * Feature 19. Biome modes: turns the biome swap on for this thread while a new DeepCaveLevel region is generated, and
 * off again on exit, also when the generation threw (so it never leaks into the world planning); on a normal exit
 * in allbiomes the region's biome layer gets the identities if its presets did not start (they normally get them
 * before the presets, WorldEntityRunPresetGenerationPatch). Block modes: rewrites the region right after the game
 * generated it, presets included, only when the generation did not throw (a region whose generation threw is
 * filled with water by the game and left alone).
 */
@ModMethodPatch(target = DeepCaveLevel.class, name = "generateRegion", arguments = {Region.class})
public class DeepCaveLevelGenerateRegionPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.This DeepCaveLevel level) {
        BiomeSwap.enterGeneration(level);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    static void onExit(@Advice.This DeepCaveLevel level, @Advice.Argument(0) Region region, @Advice.Thrown Throwable thrown) {
        BiomeSwap.exitGeneration(level, region, thrown == null);
        if (thrown == null) WorldGenRandomizer.process(level, region);
    }

}
