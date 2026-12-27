package net.minecraftforge.fluids;
public final class FluidStack {
    private final Fluid fluid;
    public FluidStack() { this(new Fluid()); }
    public FluidStack(Fluid fluid) { this.fluid = fluid; }
    public Fluid getFluid() { return fluid; }
}
