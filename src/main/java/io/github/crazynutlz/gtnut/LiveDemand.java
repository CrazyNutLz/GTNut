package io.github.crazynutlz.gtnut;

/** Implemented on a GT tile only when the verified demand mixin is selected. */
public interface LiveDemand {
    boolean gtnut$needsEnergy(Meter sample);
}
