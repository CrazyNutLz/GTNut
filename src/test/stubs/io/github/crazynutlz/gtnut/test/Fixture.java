package io.github.crazynutlz.gtnut.test;

import gregtech.api.metatileentity.BaseMetaPipeEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import net.minecraftforge.common.util.ForgeDirection;

public class Fixture extends gregtech.api.metatileentity.MetaPipeEntity {
    public long mAmperage = 1, mVoltage = 32, mCableLossPerMeter = 1;
    public BaseMetaPipeEntity base = new BaseMetaPipeEntity();
    public boolean connected = true;
    public int inventory;
    public long valid, queries;
    public IGregTechTileEntity getBaseMetaTileEntity() { return base; }
    public boolean isConnectedAtSide(ForgeDirection direction) { return connected; }
    public int func_70302_i_() { queries = queries * 31 + 1; return inventory; }
    public boolean isValidSlot(int slot) { queries = queries * 31 + slot; return (valid & (1L << slot)) != 0; }
}
