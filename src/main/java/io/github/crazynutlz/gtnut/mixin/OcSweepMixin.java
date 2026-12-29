package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.OcSweep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;

/** OC 1.12.68, only the closure that submits a search for empty directories.
 * No hook into scheduleSave, SaveDataEntry, load, file reads or the pool. */
@Mixin(targets = "li.cil.oc.common.SaveHandler$$anonfun$onWorldSave$1", remap = false)
public abstract class OcSweepMixin {
    @Redirect(method = "apply(Ljava/util/concurrent/ScheduledExecutorService;)Ljava/util/concurrent/Future;",
            at = @At(value = "INVOKE", target = "Ljava/util/concurrent/ScheduledExecutorService;submit(Ljava/lang/Runnable;)Ljava/util/concurrent/Future;"),
            require = 1, allow = 1, remap = false)
    private Future<?> gtnut$emptyFolders(ScheduledExecutorService pool, Runnable sweep) {
        return OcSweep.submit(pool, sweep);
    }
}
