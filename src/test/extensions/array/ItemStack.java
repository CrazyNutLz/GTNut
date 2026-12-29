package net.minecraft.item;
import net.minecraft.nbt.NBTTagCompound;
public class ItemStack {
    public int field_77994_a, damage;
    public NBTTagCompound nbt;
    private final Item item;
    public ItemStack(Item item) { this.item = item; }
    public Item func_77973_b() { return item; }
    public void func_77964_b(int value) { func_77973_b().setDamage(this, value); }
    public int func_77960_j() { return damage; }
    public NBTTagCompound func_77978_p() { return nbt; }
    public void func_77982_d(NBTTagCompound value) { nbt = value; }
}
