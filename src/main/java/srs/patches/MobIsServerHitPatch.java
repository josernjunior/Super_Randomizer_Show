package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.Attacker;
import necesse.entity.mobs.GameDamage;
import necesse.entity.mobs.Mob;
import necesse.entity.mobs.MobWasHitEvent;
import net.bytebuddy.asm.Advice;
import srs.ai.ExtraAIRuntime;
import srs.random.MobDamageRandomizer;

/**
 * Features 5.2 and 5.3: scales the damage dealt by enemies and bosses. Every server-side hit goes through here.
 * Feature 1.3: the attack owner's extra AI may scale it too, and both sides' extra AIs react to the hit.
 */
@ModMethodPatch(target = Mob.class, name = "isServerHit", arguments = {GameDamage.class, float.class, float.class, float.class, Attacker.class})
public class MobIsServerHitPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.This Mob target, @Advice.Argument(value = 0, readOnly = false) GameDamage damage, @Advice.Argument(4) Attacker attacker) {
        damage = MobDamageRandomizer.enterHit(damage, attacker, target);
        damage = ExtraAIRuntime.scaleOutgoing(damage, attacker);
    }

    @Advice.OnMethodExit(onThrowable = Throwable.class)
    static void onExit(@Advice.This Mob target, @Advice.Argument(4) Attacker attacker, @Advice.Return MobWasHitEvent event) {
        // Before exitHit: a hit the extra AI makes from here (Porcupine) is nested, so the randomizer leaves it alone
        ExtraAIRuntime.afterHit(target, attacker, event);
        MobDamageRandomizer.exitHit();
    }

}
