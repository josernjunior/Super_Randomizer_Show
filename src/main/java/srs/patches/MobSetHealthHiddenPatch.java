package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.Mob;
import net.bytebuddy.asm.Advice;
import srs.ai.ExtraAIRuntime;

/** Feature 1.3: a lethal health with an attacker may be changed by the mob's extra AI (Nine Lives) before it is set. */
@ModMethodPatch(target = Mob.class, name = "setHealthHidden", arguments = {int.class, float.class, float.class, Attacker.class, boolean.class})
public class MobSetHealthHiddenPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.This Mob mob, @Advice.Argument(value = 0, readOnly = false) int health, @Advice.Argument(3) Attacker attacker,
            @Advice.Argument(4) boolean fromNetworkUpdate) {
        if (health <= 0) health = ExtraAIRuntime.beforeLethal(mob, health, attacker, fromNetworkUpdate);
    }

}
