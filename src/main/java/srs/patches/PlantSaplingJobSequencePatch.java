package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.job.EntityJobWorker;
import necesse.entity.mobs.job.FoundJob;
import necesse.level.maps.levelData.jobs.PlantSaplingLevelJob;
import net.bytebuddy.asm.Advice;
import srs.random.DropRandomizer;

/**
 * Feature 2: a settler that finds a job replanting a chopped tree whose drops are swapped plants it without a sapling.
 * With one, the job would look for the sapling in storage and be skipped when there is none.
 */
@ModMethodPatch(target = PlantSaplingLevelJob.class, name = "getJobSequence", arguments = {EntityJobWorker.class, boolean.class, FoundJob.class})
public class PlantSaplingJobSequencePatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.Argument(value = 1, readOnly = false) boolean useItem, @Advice.Argument(2) FoundJob<?> foundJob) {
        if (useItem && foundJob != null && foundJob.job instanceof PlantSaplingLevelJob
                && DropRandomizer.replantsWithoutSapling((PlantSaplingLevelJob) foundJob.job)) {
            useItem = false;
        }
    }

}
