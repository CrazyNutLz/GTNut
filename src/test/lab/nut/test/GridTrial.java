package nut.test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import static nut.test.IndustrialProbe.*;

/** Test plugin extension, compiled only against a private copy of the 1.5 fixture. */
final class GridTrial {
    private final World world;
    private final Object handle, north;
    private final IndustrialProbe kit;
    private final IndustrialProbe.Machine twin;
    private final boolean fresh;
    private final Grid[] grids = new Grid[4];

    static void checkWeaving() throws Exception {
        String mode = System.getProperty("gtnut.lab.expect");
        boolean power = present("implementations.MTECable", "gtnut$select");
        boolean slots = present("CommonMetaTileEntity", "gtnut$temporarySlots");
        String actual = power ? (slots ? "both" : "power") : (slots ? "slots" : "none");
        System.out.println("GTNutGrid woven=" + actual + " requested=" + mode);
        require(actual.equals(mode), "unexpected injected methods");
        for (String name : new String[]{"BaseMetaTileEntity", "MetaTileEntity", "implementations.MTECable"}) {
            List<String> methods = new ArrayList<>();
            for (Method m : type("gregtech.api.metatileentity." + name).getDeclaredMethods()) {
                if (m.getName().contains("gtnut$")) methods.add(m.getName());
            }
            java.util.Collections.sort(methods);
            System.out.println("GTNutHooks " + name + "=" + methods);
        }
    }

    private static boolean present(String target, String method) throws Exception {
        int count = 0;
        for (Method m : type("gregtech.api.metatileentity." + target).getDeclaredMethods()) {
            if (m.getName().contains(method)) count++;
        }
        require(count <= 1, "duplicate transformation");
        return count == 1;
    }

    GridTrial(IndustrialProbe kit, World world, boolean fresh) throws Exception {
        this.world = world;
        this.kit = kit;
        this.fresh = fresh;
        require(Bukkit.isPrimaryThread() && world.getName().equals("PERSONAL_DIM_1120")
                && world.getPlayers().isEmpty() && world.isChunkLoaded(0, 0)
                && world.isChunkLoaded(1, 0), "synthetic grid location");
        handle = get(world, "getHandle");
        north = field(kit.side, "NORTH");
        Class<?> prefixes = type("gregtech.api.enums.OrePrefixes");
        Object material = field(type("gregtech.api.enums.Materials"), "Tin");
        twin = kit.new Machine(type("gregtech.api.util.GTOreDictUnificator")
                .getMethod("get", prefixes, Object.class, long.class)
                .invoke(null, field(prefixes, "cableGt02"), material, 1L));
        require((Long) read(twin.prototype, "mAmperage") >= 2, "undersized cable");
        for (int i = 0; i < grids.length; i++) grids[i] = new Grid(i);
    }

    private static Object meta(Object tile) throws Exception {
        return get(tile, "getMetaTileEntity");
    }

    private static long energy(Object tile) throws Exception {
        return (Long) get(meta(tile), "getEUVar");
    }

    private static String consumers(Object tile) throws Exception {
        Object node = get(tile, "getNode");
        if (node == null || !type("gregtech.api.graphs.PowerNode").isInstance(node)) return "-";
        Object list = read(node, "mConsumers");
        return (list.getClass() == ArrayList.class ? "" : "other")
                + ((List<?>) list).size() + ((Boolean) read(node, "mHadVoltage") ? "V" : "C");
    }

    private void toggle(Object pipe, Object side, boolean state) throws Exception {
        Object cable = meta(pipe);
        Method check = cable.getClass().getMethod("isConnectedAtSide", kit.side);
        if ((Boolean) check.invoke(cable, side) != state) {
            cable.getClass().getMethod(state ? "connect" : "disconnect", kit.side).invoke(cable, side);
        }
        require((Boolean) check.invoke(cable, side) == state, "connection unchanged");
    }

    final class Grid {
        final int id, y;
        final long loss;
        final Object[] gens, loads;
        final Object first, second;
        final Inventory[] inputs, outputs, chests;
        final long[] timers;
        long time = -1L;

        Grid(int id) throws Exception {
            this.id = id;
            y = 221 + 6 * id;
            gens = new Object[id < 2 ? 1 : 2];
            loads = new Object[id == 0 ? 1 : id == 3 ? 3 : 2];
            inputs = new Inventory[loads.length];
            outputs = new Inventory[loads.length];
            chests = new Inventory[loads.length];
            timers = new long[gens.length + loads.length + 2];
            gens[0] = kit.turbine.at(handle, 14, y, 5, fresh, kit.east);
            if (gens.length == 2) gens[1] = kit.turbine.at(handle, 15, y, 4, fresh, kit.south);
            for (int i = 0; i < loads.length; i++) {
                int x = i == 0 ? 17 : 16, z = i == 0 ? 5 : i == 1 ? 6 : 4;
                loads[i] = kit.furnace.at(handle, x, y, z, fresh, i == 0 ? kit.south : kit.east);
                if (fresh) {
                    Object tile = meta(loads[i]);
                    tile.getClass().getMethod("setMainFacing", kit.side).invoke(tile, i == 0 ? north : kit.west);
                }
                chests[i] = kit.inventory(world, x, y - 2, z, Material.CHEST, fresh);
                outputs[i] = kit.inventory(world, x, y - 1, z, Material.HOPPER, fresh);
                inputs[i] = kit.inventory(world, x, y + 1, z, Material.HOPPER, fresh);
            }
            IndustrialProbe.Machine wire = gens.length == 1 ? kit.tin : twin;
            loss = 2 * (Long) read(wire.prototype, "mCableLossPerMeter");
            require(loss > 0 && loss < 32, "invalid loss");
            first = wire.at(handle, 15, y, 5, fresh, null);
            second = wire.at(handle, 16, y, 5, fresh, null);
            kit.connected(first, fresh, false);
            kit.connected(second, fresh, loads.length > 1);
            if (fresh && gens.length == 2) toggle(first, north, true);
            if (fresh && loads.length == 3) toggle(second, north, true);
        }

        void fuel() throws Exception {
            for (Object g : gens) {
                require(energy(g) == 0 && tank(g) == 0, "generator not empty");
                int filled = (Integer) g.getClass().getMethod("fill", kit.side, kit.fluid, boolean.class)
                        .invoke(g, kit.west, kit.steam.invoke(null, (long) STEAM), true);
                require(filled == STEAM, "partial steam fill");
            }
        }

        int tank(Object g) throws Exception {
            Object fluid = read(meta(g), "mFluid");
            return fluid == null ? 0 : (Integer) read(fluid, "amount");
        }

        void clock(Object t, int n, long now) throws Exception {
            long value = (Long) get(t, "getTimer");
            require(time < 0 || value - timers[n] == now - time, "clock drift on grid " + id + "/" + n);
            timers[n] = value;
        }

        void audit(int tick, boolean open, boolean finish) throws Exception {
            long now = world.getFullTime();
            long packets = 0, total = 0;
            int slot = 0;
            StringBuilder row = new StringBuilder("GTNutGrid tick=").append(tick).append(" group=").append(id);
            clock(first, slot++, now);
            clock(second, slot++, now);
            if (!open) require(kit.connected(first, false, false) && kit.connected(second, false, loads.length > 1),
                    "missing cable");
            for (Object g : gens) {
                clock(g, slot++, now);
                int steam = tank(g);
                int used = STEAM - steam;
                long eu = energy(g);
                long produced = (long) (used / kit.fuelPerUse) * kit.euPerUse;
                require(steam >= 0 && used >= 0 && used % kit.fuelPerUse == 0 && eu >= 0 && produced >= eu
                        && (produced - eu) % 33 == 0 && (Long) get(g, "getOutputVoltage") == 32, "generator debit");
                packets += (produced - eu) / 33;
                row.append(" gen=").append(steam).append('/').append(eu).append('/').append((produced - eu) / 33);
            }
            for (int k = 0; k < loads.length; ++k) {
                Object t = loads[k];
                clock(t, slot++, now);
                int queued = kit.items(inputs[k], Material.COBBLESTONE) + kit.count(t, kit.input, 4);
                int pending = kit.items(outputs[k], Material.STONE) + kit.count(t, kit.output, 1);
                int made = kit.items(chests[k], Material.STONE);
                int max = (Integer) get(t, "getMaxProgress"), at = (Integer) get(t, "getProgress");
                long eu = energy(t);
                require(eu >= 0 && (max == 0 || max == 128) && queued + pending + made + (max > 0 ? 1 : 0)
                        == (fresh && tick <= 980 ? 0 : 1), "grid material balance");
                require(!finish || made == 1, "unfinished load " + id + "/" + k);
                total += eu + (pending + made) * 512L + 4L * at;
                row.append(" load=").append(eu).append('/').append(made).append('/').append(at);
            }
            time = now;
            System.out.println(row.append(" packets=").append(packets).append(" loss=").append(loss)
                    .append(" accounted=").append(total).append(" sinks=").append(consumers(first))
                    .append(',').append(consumers(second)));
            require(packets * (32 - loss) == total && (!open || packets == 0), "wire energy mismatch " + id);
        }
    }

    void step(int tick) throws Exception {
        if (fresh && tick == 788) {
            toggle(grids[1].first, kit.east, false);
            toggle(grids[1].second, kit.west, false);
        }
        if (fresh && tick == 810) for (Grid grid : grids) grid.fuel();
        if (fresh && tick == 890) {
            grids[1].audit(tick, true, false);
            toggle(grids[1].first, kit.east, true);
            toggle(grids[1].second, kit.west, true);
        }
        if (fresh && tick == 980) {
            for (Grid grid : grids) {
                grid.audit(tick, false, false);
                for (Inventory input : grid.inputs) input.setItem(0, new ItemStack(Material.COBBLESTONE, 1));
            }
        }
        if (tick == 1050 || tick == 1250 || tick == 1500 || tick == 5600) {
            for (Grid grid : grids) grid.audit(tick, false, !fresh || tick >= 1500);
            System.out.println("GTNutGrid ordinary=" + consumers(kit.lookup.invoke(handle, 2, 105, 1)));
        }
    }
}
