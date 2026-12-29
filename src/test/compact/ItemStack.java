package net.minecraft.item;

public final class ItemStack {
    public int field_77994_a;
    public final int id, key, limit;
    public static long calls;
    public ItemStack(int id, int key, int amount, int limit) {
        this.id = id;
        this.key = key;
        this.field_77994_a = amount;
        this.limit = limit;
    }
    public int func_77976_d() { calls = calls * 131 + id; return limit; }
    @Override public int hashCode() { return key; }
    @Override public boolean equals(Object other) { return other instanceof ItemStack stack && key == stack.key; }
}
