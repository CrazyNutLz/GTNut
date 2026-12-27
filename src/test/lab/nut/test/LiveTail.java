package nut.test;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import static nut.test.IndustrialProbe.*;

/** Eight new, isolated lanes after timing, each stopped inside a real 128-tick recipe. */
final class LiveTail {
    private final IndustrialProbe kit;
    private final Object gen, a, b, furnace;
    private final Inventory in, out, chest;
    private final World world;
    private final boolean fresh;
    private static final int Y = 247;

    LiveTail(IndustrialProbe kit, World world, boolean fresh) throws Exception {
        this.kit = kit;
        this.fresh = fresh;
        this.world = world;
        require(Bukkit.isPrimaryThread() && world.getName().matches("PERSONAL_DIM_114[0-7]")
                && world.getPlayers().isEmpty() && world.isChunkLoaded(0, 0)
                && world.isChunkLoaded(1, 0), "tail fixture guards");
        Object handle = get(world, "getHandle");
        gen = kit.turbine.at(handle, 14, Y, 5, fresh, kit.east);
        furnace = kit.furnace.at(handle, 17, Y, 5, fresh, kit.south);
        if (fresh) {
            Object target = get(furnace, "getMetaTileEntity");
            target.getClass().getMethod("setMainFacing", kit.side).invoke(target, field(kit.side, "NORTH"));
        }
        a = kit.tin.at(handle, 15, Y, 5, fresh, null);
        b = kit.tin.at(handle, 16, Y, 5, fresh, null);
        if (fresh) {
            kit.connected(a, true, false);
            kit.connected(b, true, false);
        }
        in = kit.inventory(world, 17, Y + 1, 5, Material.HOPPER, fresh);
        out = kit.inventory(world, 17, Y - 1, 5, Material.HOPPER, fresh);
        chest = kit.inventory(world, 17, Y - 2, 5, Material.CHEST, fresh);
    }

    void step(int tick) throws Exception {
        if (fresh && tick == 5760) {
            int amount = (Integer) gen.getClass().getMethod("fill", kit.side, kit.fluid, boolean.class)
                    .invoke(gen, kit.west, kit.steam.invoke(null, (long) STEAM), true);
            require(amount == STEAM, "tail steam fill");
        }
        if (fresh && tick == 5950) in.setItem(0, new ItemStack(Material.COBBLESTONE, 1));
        if (fresh ? tick == 6000 : tick == 100 || tick == 300 || tick == 1500) audit(tick);
    }

    void audit(int tick) throws Exception {
        require(kit.connected(a, false, false) && kit.connected(b, false, false), "tail cable");
        Object generator = get(gen, "getMetaTileEntity");
        Object tank = read(generator, "mFluid");
        int steam = tank == null ? 0 : (Integer) read(tank, "amount");
        long stored = (Long) get(generator, "getEUVar");
        long received = (Long) get(get(furnace, "getMetaTileEntity"), "getEUVar");
        int left = kit.items(in, Material.COBBLESTONE) + kit.count(furnace, kit.input, 4);
        int pending = kit.items(out, Material.STONE) + kit.count(furnace, kit.output, 1);
        int made = kit.items(chest, Material.STONE);
        int max = (Integer) get(furnace, "getMaxProgress"), progress = (Integer) get(furnace, "getProgress");
        int burned = STEAM - steam;
        long generated = (long) (burned / kit.fuelPerUse) * kit.euPerUse;
        System.out.println("GTNutTail tick=" + tick + " id=" + world.getName().substring(13)
                + " clock=" + world.getFullTime() + " steam=" + steam + " gen=" + stored
                + " eu=" + received + " step=" + progress + " max=" + max + " pending=" + pending
                + " made=" + made);
        require(left == 0 && (max == 128 || max == 0) && made + pending + (max == 0 ? 0 : 1) == 1,
                "tail inventory");
        require(burned >= 0 && burned % kit.fuelPerUse == 0 && stored >= 0 && received >= 0 && generated >= stored
                && (generated - stored) % 33 == 0
                && (generated - stored) / 33 * 30 == received + (pending + made) * 512 + progress * 4L,
                "tail EU");
        if (fresh) require(max == 128 && progress > 0 && progress < 128, "not stopped in a live recipe");
        else if (tick != 100) require(progress == 0 && made == 1 && max == 0 && steam == 7210
                && stored == 3072 && received == 2068, "tail outcome");
    }
}
