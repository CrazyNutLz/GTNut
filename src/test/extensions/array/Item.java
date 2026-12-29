package net.minecraft.item;
public final class Item {
    public static final Item VALID = new Item();
    public static int func_150891_b(Item item) { assert item == VALID; return 32767; }
    public static Item func_150899_d(int id) { return id == 32767 ? VALID : null; }
    void setDamage(ItemStack stack, int d) { stack.damage = d; }
}
