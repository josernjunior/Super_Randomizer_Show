package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.PlayerMob;
import necesse.gfx.camera.GameCamera;
import necesse.gfx.drawables.LevelDrawUtils;
import necesse.level.maps.layers.WeatherLevelLayer;
import net.bytebuddy.asm.Advice;
import srs.random.BiomeSwap;

/**
 * Feature 19, allbiomes: the wind particles of each block (client) come from the block's identity: tickTileEffects
 * reads level.getBiome and getWindModifier per block inside an identity context.
 */
@ModMethodPatch(target = WeatherLevelLayer.class, name = "tickTileEffects", arguments = {GameCamera.class, PlayerMob.class, LevelDrawUtils.DrawArea.class})
public class WeatherTickTileEffectsPatch {

    @Advice.OnMethodEnter
    static boolean onEnter() {
        return BiomeSwap.enterIdentityContext();
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    static void onExit(@Advice.Enter boolean opened) {
        if (opened) BiomeSwap.exitIdentityContext();
    }

}
