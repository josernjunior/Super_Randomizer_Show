package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.ai.behaviourTree.BehaviourTreeAI;
import net.bytebuddy.asm.Advice;
import srs.ai.ExtraAIRuntime;

/**
 * Feature 1.3: after the original AI ticked, the mob's extra AI runs with the target the original chose. On enter,
 * the movement packet state is noted, so a movement AI's repeated steer doesn't send a packet every tick.
 */
@ModMethodPatch(target = BehaviourTreeAI.class, name = "tick", arguments = {})
public class BehaviourTreeAITickPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.This BehaviourTreeAI<?> ai) {
        ExtraAIRuntime.beforeAITick(ai.mob);
    }

    @Advice.OnMethodExit
    static void onExit(@Advice.This BehaviourTreeAI<?> ai) {
        ExtraAIRuntime.afterAITick(ai.mob, ai.blackboard);
    }

}
