package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.DemandGrid;
import java.lang.ref.WeakReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "gregtech.api.graphs.consumers.NodeGTBaseMetaTile", remap = false)
public abstract class HeadMixin implements DemandGrid.Head {
    @Unique private transient WeakReference<DemandGrid> gtnut$membership;

    @Override public final DemandGrid gtnut$grid() {
        return gtnut$membership == null ? null : gtnut$membership.get();
    }

    @Override public final void gtnut$remember(DemandGrid state) {
        gtnut$membership = new WeakReference<>(state);
    }
}
