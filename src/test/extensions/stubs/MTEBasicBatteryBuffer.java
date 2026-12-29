package gregtech.api.metatileentity.implementations;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import net.minecraft.nbt.NBTTagCompound;

public class MTEBasicBatteryBuffer {
    public long energy;
    public IGregTechTileEntity host;
    public IGregTechTileEntity getBaseMetaTileEntity() { return host; }
    public void loadNBTData(NBTTagCompound tag) { energy = tag.stored; }
    public void onFirstTick(IGregTechTileEntity tile) {}
    public void onRemoval() {}
}
