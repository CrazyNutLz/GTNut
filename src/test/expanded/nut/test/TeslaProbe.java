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

    // Register a short-lived sender with the tower capability pair. The real utility
    // generates its targets, then removes it without advancing time or sending EU.
    void routes(Set<?> sources) throws Exception {
        Class<?> origin = type("tectech.mechanics.tesla.ITeslaConnectable");
        Class<?> target = type("tectech.mechanics.tesla.ITeslaConnectableSimple");
        Object map = type("com.google.common.collect.ArrayListMultimap").getMethod("create").invoke(null);
        Object position = get(nodes[0], "getTeslaPosition");
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(origin.getClassLoader(), new Class<?>[]{origin},
                (self, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(self);
                        case "equals": return self == args[0];
                        case "getTeslaDimension": return 1274;
                        case "getTeslaPosition": return position;
                        case "getTeslaTransmissionCapability": return (byte) 1;
                        case "getTeslaReceptionCapability": return (byte) 0;
                        case "getTeslaTransmissionRange": return 20;
                        case "getTeslaNodeMap": return map;
                        default: throw new AssertionError("unexpected route method " + method);
                    }
                });
        int count = sources.size();
        try {
            util.getMethod("generateTeslaNodeMap", origin).invoke(null, proxy);
            Collection<?> edges = (Collection<?>) multimap.getMethod("values").invoke(map);
            require(sources.contains(proxy) && edges.size() == 2 && edges.contains(nodes[0])
                    && edges.contains(nodes[1]), "wrong eligible route count " + edges.size());
        } finally {
            util.getMethod("teslaSimpleNodeSetRemove", target).invoke(null, proxy);
        }
        require(sources.size() == count && !sources.contains(proxy), "test sender left registered");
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
            require((Byte) get(node, "getTeslaTransmissionCapability") == 2
                    && (Byte) get(node, "getTeslaReceptionCapability") == 1 && values.isEmpty(),
                    "unexpected small coil route " + i + " size=" + values.size());
            require((Long) get(node, "getEUVar") == 0, "unfunded Tesla charge");
            if (probe && patch) {
                Object nbt = kit.nbt.getConstructor().newInstance();
                te.getMethod("func_145841_b", kit.nbt).invoke(bases[i], nbt);
                // Nonzero, distinct test balances only on the detached NBT. The live
                // fixture remains empty, and no detached object ever joins a world.
                long testEU = 257L + i;
                kit.nbt.getMethod("func_74772_a", String.class, long.class).invoke(nbt, "mStoredEnergy", testEU);
                Object clone = te.getMethod("func_145827_c", kit.nbt).invoke(null, nbt);
                require(clone != null && get(clone, "getWorld") == null, "expected an unbound tile");
                Object copy = get(clone, "getMetaTileEntity");
                require(copy != null && copy.getClass() == coil && copy != node
                        && !simple.contains(copy) && !sources.contains(copy) && simple.size() == count,
                        "unbound Tesla partially registered");
                require((Long) get(copy, "getEUVar") == testEU && (Long) get(node, "getEUVar") == 0,
                        "detached coil energy changed");
            }
        }
        routes(sources);
        System.out.println("GTNutTesla tick=" + tick + " id=" + machine.id
                + " coils=4 nativeEdges=0 eligibleEdges=2 dimensions=2 unbound="
                + (probe && patch ? 4 : 0) + " hook=" + patch);
    }
}
