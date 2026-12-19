package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.world.biomeGenerator.BiomeGeneratorStack;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, biome modes: while a surface, cave or deep cave region is generated, the biome the game reads per block
 * (written to the region's biome layer, and the terrain's beach rule) is the swapped one. getLazyBiomeID, which the
 * world planning uses, is never touched.
 */
@ModMethodPatch(target = BiomeGeneratorStack.class, name = "getExpensiveBiomeID", arguments = {int.class, int.class})
public class BiomeGeneratorStackExpensivePatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.Return(readOnly = false) int biomeID) {
        biomeID = BiomeSwap.swapGenerated(biomeID);
    }

}
