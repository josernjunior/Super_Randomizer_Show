package srs.patches;

import java.util.List;
import necesse.engine.gameLoop.tickManager.TickManager;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.PlayerMob;
import necesse.gfx.camera.GameCamera;
import necesse.gfx.drawables.OrderableDrawables;
import necesse.level.maps.Level;
import net.bytebuddy.asm.Advice;
import srs.ai.ExtraAIRuntime;

/** Feature 1.3: a mob with the Shy Ghost buff is not drawn (the game only hides invisible HumanMobs). */
@ModMethodPatch(target = Mob.class, name = "addDrawablesLoop", arguments = {List.class, OrderableDrawables.class, OrderableDrawables.class,
        Level.class, int.class, int.class, TickManager.class, GameCamera.class, PlayerMob.class, boolean.class})
public class MobAddDrawablesLoopPatch {

    @Advice.OnMethodEnter(skipOn = Advice.OnNonDefaultValue.class)
    static boolean onEnter(@Advice.This Mob mob, @Advice.Argument(9) boolean fromMount) {
        return ExtraAIRuntime.hideDrawing(mob, fromMount);
    }

}
