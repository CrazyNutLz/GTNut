package net.minecraft.tileentity;
import net.minecraft.nbt.NBTTagCompound;
public class TileEntity {
    public long charge;
    public void func_145841_b(NBTTagCompound nbt) { nbt.func_74772_a("charge", charge); }
    public void func_145839_a(NBTTagCompound nbt) { charge = nbt.func_74763_f("charge"); }
}
