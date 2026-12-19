package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.world.biomeGenerator.BiomeGeneratorStack;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, biome modes: while a surface, cave or deep cave region is generated, the spread biome (which picks the
 * water, rock, beach and ground tiles, and where each biome's GeneratorPlaceFactory decorates) is the swapped one.
 */
@ModMethodPatch(target = BiomeGeneratorStack.class, name = "getSpreadBiomeID", arguments = {int.class, int.class})
public class BiomeGeneratorStackSpreadPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.Return(readOnly = false) int biomeID) {
        biomeID = BiomeSwap.swapGenerated(biomeID);
    }

}
