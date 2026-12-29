package com.Nxer.TwistSpaceTechnology.common.machine.multiMachineClasses;
import net.minecraft.nbt.NBTTagCompound;
public class GTCM_MultiMachineBase {
    public int loaded;
    public void loadNBTData(NBTTagCompound tag) { loaded++; }
    public void saveNBTData(NBTTagCompound tag) {}
}
