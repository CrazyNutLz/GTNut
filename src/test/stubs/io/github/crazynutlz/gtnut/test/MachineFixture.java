package io.github.crazynutlz.gtnut.test;

import gregtech.api.covers.CoverRegistry;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.covers.Cover;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

public class MachineFixture extends TileEntity implements IGregTechTileEntity {
    public long fixtureEu;
    public boolean usable = true;
    public final Cover[] covers = new Cover[6];
    public MachineFixture() { java.util.Arrays.fill(covers, CoverRegistry.NO_COVER); }
    public boolean isServerSide() { return true; }
    public boolean isDead() { return removed; }
    public final boolean canAccessData() { return usable; }
    public final Cover getCoverAtSide(ForgeDirection side) {
        return side == ForgeDirection.UNKNOWN ? CoverRegistry.NO_COVER : covers[side.ordinal()];
    }
}
