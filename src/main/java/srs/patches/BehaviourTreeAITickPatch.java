package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.ai.behaviourTree.BehaviourTreeAI;
import net.bytebuddy.asm.Advice;
import srs.ai.ExtraAIRuntime;

/** Feature 1.3: after the original AI ticked, the mob's extra AI runs with the target the original chose. */
@ModMethodPatch(target = BehaviourTreeAI.class, name = "tick", arguments = {})
public class BehaviourTreeAITickPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This BehaviourTreeAI<?> ai) {
        ExtraAIRuntime.afterAITick(ai.mob, ai.blackboard);
    }

}
