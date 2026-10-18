package srs.patches;

import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.entity.mobs.job.EntityJobWorker;
import necesse.entity.mobs.job.JobTypeHandler;
import necesse.level.maps.levelData.jobs.PlantSaplingLevelJob;
import net.bytebuddy.asm.Advice;
import srs.random.DropRandomizer;

/**
 * Feature 2: the settler that chops a tree whose drops are swapped replants it right away without a sapling. The
 * chopping job adds the replanting with this method, which with a sapling would only be valid while the settler
 * carries one picked up from the tree's drops.
 */
@ModMethodPatch(target = PlantSaplingLevelJob.class, name = "getActiveJob", arguments = {EntityJobWorker.class, JobTypeHandler.TypePriority.class, boolean.class})
public class PlantSaplingActiveJobPatch {

    @Advice.OnMethodEnter
    static void onEnter(@Advice.This PlantSaplingLevelJob job, @Advice.Argument(value = 2, readOnly = false) boolean useItem) {
        if (useItem && DropRandomizer.replantsWithoutSapling(job)) useItem = false;
    }

}
