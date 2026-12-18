package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.gfx.gameTexture.GameTexture;
import necesse.gfx.gameTexture.GameTextureSection;
import necesse.gfx.gameTexture.SharedGameTexture;
import net.bytebuddy.asm.Advice;
import srs.random.VisualReload;

/**
 * Feature 13c: remembers where each texture went in the atlases (walls, logic gates, particles), so the visual rotation
 * can rewrite its piece, and gives a rebuilt object its old piece back instead of adding to an atlas that is closed.
 */
@ModMethodPatch(target = SharedGameTexture.class, name = "addTexture", arguments = {GameTexture.class})
public class SharedGameTextureAddPatch {

    @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
    static GameTextureSection onEnter(@Advice.This SharedGameTexture atlas, @Advice.Argument(0) GameTexture texture) {
        return VisualReload.reuseSection(atlas, texture);
    }

    @Advice.OnMethodExit
    static void onExit(@Advice.Enter GameTextureSection reused, @Advice.This SharedGameTexture atlas, @Advice.Argument(0) GameTexture texture,
                       @Advice.Return(readOnly = false) GameTextureSection section) {
        if (reused != null) {
            section = reused;
        } else {
            VisualReload.onAtlasAdd(atlas, texture, section);
        }
    }

}
