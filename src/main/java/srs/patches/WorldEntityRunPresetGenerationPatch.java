package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.engine.world.WorldEntity;
import necesse.level.maps.regionSystem.Region;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: the presets of a new cave or deep cave region run in an identity context, so cave chest rooms
 * and ruins (picked by level.getBiome at their centre) come from the identity. The exit closes exactly the context the
 * enter opened, also when the presets threw.
 */
@ModMethodPatch(target = WorldEntity.class, name = "runPresetGenerationInRegion", arguments = {int.class, Region.class, int.class})
public class WorldEntityRunPresetGenerationPatch {

    @Advice.OnMethodEnter
    static boolean onEnter(@Advice.Argument(1) Region region) {
        return BiomeSwap.presetsStarting(region);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    static void onExit(@Advice.Enter boolean opened) {
        if (opened) BiomeSwap.exitIdentityContext();
    }

}
