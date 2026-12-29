package nut.test;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Set;
import org.bukkit.Bukkit;

import static nut.test.IndustrialProbe.*;

/** Disposable isolated server only. Exercise real coils and the real unbound NBT entry point. */
final class TeslaProbe {
    final Class<?> coil = type("tectech.thing.metaTileEntity.single.MTETeslaCoil");
    final Class<?> util = type("tectech.mechanics.tesla.ITeslaConnectable$TeslaUtil");
    final Class<?> multimap = type("com.google.common.collect.Multimap");
    final Class<?> te = type("net.minecraft.tileentity.TileEntity");
    final IndustrialProbe.Machine machine;
    final IndustrialProbe kit;
    final Object[] bases = new Object[4], nodes = new Object[4];
    final boolean patch;

    TeslaProbe(IndustrialProbe kit, boolean create, boolean patch) throws Exception {
        this.kit = kit;
        this.patch = patch;
        boolean hooked = java.util.Arrays.stream(util.getDeclaredMethods())
                .anyMatch(m -> m.getName().contains("gtnut$waitForWorld"));
        require(hooked == patch, "Tesla hook " + hooked);
        Class<?> tt = type("tectech.thing.CustomItemList");
        machine = kit.new Machine(tt.getMethod("get", long.class, Object[].class)
                .invoke(field(tt, "Machine_TeslaCoil_1by1_LV"), 1L, new Object[0]));
        for (int i = 0; i < 4; ++i) {
            org.bukkit.World w = Bukkit.getWorld("PERSONAL_DIM_" + (1274 + i / 2));
            require(w.isChunkLoaded(0, 0) && w.getPlayers().isEmpty(), "Tesla fixture unavailable");
            bases[i] = machine.at(get(w, "getHandle"), 1 + 4 * (i % 2), 215, 9, create, kit.east);
            nodes[i] = get(bases[i], "getMetaTileEntity");
            require(nodes[i].getClass() == coil, "unexpected Tesla class");
        }
    }

    Set<?> registry(String name) throws Exception {
        Field f = util.getDeclaredField(name);
        f.setAccessible(true);
        return (Set<?>) f.get(null);
    }

    void audit(int tick, boolean probe) throws Exception {
        require(Bukkit.isPrimaryThread(), "async Tesla check");
        Set<?> simple = registry("teslaSimpleNodeSet"), sources = registry("teslaNodeSet");
        int count = simple.size();
        for (int i = 0; i < 4; i++) {
            Object node = nodes[i];
            require(simple.contains(node) && sources.contains(node), "Tesla registration " + i);
            require((Integer) get(node, "getTeslaDimension") == 1274 + i / 2, "Tesla world");
            Object edges = get(node, "getTeslaNodeMap");
            Collection<?> values = (Collection<?>) multimap.getMethod("values").invoke(edges);
            require(values.size() == 1 && values.iterator().next() == nodes[i ^ 1],
                    "Tesla duplicate, missing, or cross-dimensional target " + i + " size=" + values.size());
            require((Long) get(node, "getEUVar") == 0, "unfunded Tesla charge");
            if (probe && patch) {
                Object nbt = kit.nbt.getConstructor().newInstance();
                te.getMethod("func_145841_b", kit.nbt).invoke(bases[i], nbt);
                Object clone = te.getMethod("func_145827_c", kit.nbt).invoke(null, nbt);
                require(clone != null && get(clone, "getWorld") == null, "expected an unbound tile");
                Object copy = get(clone, "getMetaTileEntity");
                require(copy != null && copy.getClass() == coil && copy != node
                        && !simple.contains(copy) && !sources.contains(copy) && simple.size() == count,
                        "unbound Tesla partially registered");
            }
        }
        System.out.println("GTNutTesla tick=" + tick + " id=" + machine.id + " edges=4 dimensions=2 unbound="
                + (probe && patch ? 4 : 0) + " hook=" + patch);
    }
}
