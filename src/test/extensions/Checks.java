import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.*;
import gregtech.api.metatileentity.implementations.*;
import net.minecraft.world.World;
import net.minecraft.nbt.NBTTagCompound;
import tectech.mechanics.tesla.ITeslaConnectable.TeslaUtil;
import tectech.thing.metaTileEntity.single.MTETeslaCoil;

public final class Checks {
    static final class Tile implements IGregTechTileEntity {
        final int x;
        World world;
        Tile(int x, Integer dim) {
            this.x = x;
            if (dim != null) world = new World(dim);
        }
        public World getWorld() { return world; }
        public int getXCoord() { return x; }
    }
    static MTETeslaCoil coil(int x, Integer dim) {
        var c = new MTETeslaCoil();
        c.host = new Tile(x, dim);
        return c;
    }
    static void load(MTETeslaCoil node, long stored) {
        var tag = new NBTTagCompound();
        tag.stored = stored;
        node.loadNBTData(tag);
        assert node.energy == stored;
    }
    static void start(MTETeslaCoil node, int dim) {
        ((Tile) node.host).world = new World(dim);
        node.onFirstTick(node.host);
    }

    static void network(boolean patched, boolean bound, int dimension, int distance) {
        var a = coil(0, null);
        load(a, 500);
        start(a, 42);
        var b = coil(distance, bound ? dimension : null);
        b.receiver = true;
        boolean npe = false;
        try {
            load(b, 11);
        } catch (NullPointerException ex) {
            if (!ex.getStackTrace()[0].getMethodName().equals("getTeslaDimension")) throw ex;
            npe = true;
        }
        assert npe == (!bound && !patched);
        assert b.energy == 11;
        start(b, dimension);
        boolean near = dimension == 42 && distance <= 20;
        assert b.getTeslaNodeMap().size() == (near ? 1 : 0);
        assert a.getTeslaNodeMap().size() == (near && !npe ? 1 : 0);
        start(b, dimension);
        load(b, 11);
        var transfer = TeslaUtil.powerTeslaNodeMap(a);
        boolean deliver = near && !npe;
        assert transfer.size() == (deliver ? 1 : 0);
        assert a.energy == (deliver ? 468 : 500);
        assert b.energy == (deliver ? 43 - distance : 11);
        assert a.energy + b.energy == 511 - (deliver ? distance : 0);
        if (deliver) assert transfer.get(b) == 1;
        b.onRemoval();
        assert a.getTeslaNodeMap().isEmpty();
        long after = a.energy;
        TeslaUtil.powerTeslaNodeMap(a);
        assert a.energy == after;
        a.onRemoval();
    }

    static void dispatch() {
        var tile = new BaseMetaTileEntity();
        var sentinel = new IllegalStateException("sentinel");
        MetaTileEntity[] machines = {new MetaTileEntity(), new MTEBasicTank(), new MTEBasicMachine(),
                new MTEMultiBlockBase(), new MTEBasicMachine() {
                    @Override public void onPreTick(IGregTechTileEntity t, long n) {
                        super.onPreTick(t, -n);
                    }
                    @Override public void onPostTick(IGregTechTileEntity t, long n) {
                        if (n == 0) throw sentinel;
                        super.onPostTick(t, -n);
                    }
                }};
        for (int i = 0; i < 10000; i++) {
            int k = i % machines.length;
            var machine = machines[k];
            tile.mMetaTileEntity = machine;
            tile.mTickTimer = 123L * i;
            long pre = machine.pre, post = machine.post;
            tile.doPreTick();
            tile.doPostTick();
            long delta = k == 4 ? -tile.mTickTimer : tile.mTickTimer;
            assert machine.machine == tile && machine.pre == pre + delta && machine.post == post + delta;
        }
        tile.mTickTimer = 0;
        try { tile.doPostTick(); throw new AssertionError(); }
        catch (IllegalStateException e) { assert e == sentinel; }
    }

    public static void main(String[] args) {
        boolean patched = args[0].equals("patched");
        dispatch();
        for (int i = 0; i < 32; i++) {
            for (boolean bound : new boolean[]{false, true})
                for (int dim : new int[]{42, -1})
                    for (int distance : new int[]{1, 3, 20, 21})
                        network(patched, bound, dim, distance);
        }
        System.out.println("PASS " + args[0] + " 512 Tesla lifecycles including original failure controls, 10000 dispatch pairs");
    }
}
