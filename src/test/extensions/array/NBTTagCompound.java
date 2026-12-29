package net.minecraft.nbt;
import java.util.LinkedHashMap;
public class NBTTagCompound extends NBTBase {
    public final LinkedHashMap<String,Object> data = new LinkedHashMap<>();
    public void func_74778_a(String k, String v) { data.put(k,v); }
    public void func_74768_a(String k, int v) { data.put(k,v); }
    public void func_74772_a(String k, long v) { data.put(k,v); }
    public void func_74777_a(String k, short v) { data.put(k,v); }
    public void func_74782_a(String k, NBTBase v) { data.put(k,v); }
    public String func_74779_i(String k) { return (String) data.getOrDefault(k,""); }
    public int func_74762_e(String k) { return ((Number)data.getOrDefault(k,0)).intValue(); }
    public long func_74763_f(String k) { return ((Number)data.getOrDefault(k,0)).longValue(); }
    public short func_74765_d(String k) { return ((Number)data.getOrDefault(k,0)).shortValue(); }
    public boolean func_74764_b(String k) { return data.containsKey(k); }
    public boolean func_150297_b(String k, int t) { return t == 10 && data.get(k) instanceof NBTTagCompound; }
    public NBTTagCompound func_74775_l(String k) {
        return data.get(k) instanceof NBTTagCompound c ? c : new NBTTagCompound();
    }
    public boolean func_82582_d() { return data.isEmpty(); }
    public String toString() { return data.toString(); }
}
