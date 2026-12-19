package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.level.maps.Level;
import necesse.level.maps.biomes.Biome;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: Level.getBiome gives the identity of the recorded terrain only inside an identity context
 * (rain rows, wind per block, presets of a new cave region); everything else gets the terrain. Called very often, so
 * the first thing read is a plain static boolean, false unless allbiomes is on.
 */
@ModMethodPatch(target = Level.class, name = "getBiome", arguments = {int.class, int.class})
public class LevelGetBiomePatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This Level level, @Advice.Return(readOnly = false) Biome biome) {
        if (BiomeSwap.identityOn) biome = BiomeSwap.identityBiome(level, biome);
    }

}
