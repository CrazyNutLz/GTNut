import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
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

    // The original route checks the sender's own capabilities. A small coil (2/1)
    // cannot transmit to a peer. Simulate a compatible origin (tower profile 1/0)
    // separately, keeping the tested load, receiver and route from the real jar.
    static final class Sender extends MTETeslaCoil {
        public byte getTeslaTransmissionCapability() { return 1; }
        public byte getTeslaReceptionCapability() { return 0; }
    }
    static void network(boolean patched, boolean bound, int dimension, int distance, boolean eligible) {
        MTETeslaCoil a = eligible ? new Sender() : new MTETeslaCoil();
        a.host = new Tile(0, null);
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
        assert b.getTeslaTransmissionCapability() == 2 && b.getTeslaReceptionCapability() == 1;
        assert b.getTeslaNodeMap().isEmpty();
        assert a.getTeslaNodeMap().size() == (eligible && near && !npe ? 1 : 0);
        start(b, dimension);
        load(b, 11);
        var transfer = TeslaUtil.powerTeslaNodeMap(a);
        boolean deliver = eligible && near && !npe;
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

    public static void main(String[] args) {
        boolean patched = args[0].equals("patched");
        for (int i = 0; i < 32; i++) {
            for (boolean bound : new boolean[]{false, true})
                for (int dim : new int[]{42, -1})
                    for (int distance : new int[]{1, 3, 20, 21})
                        for (boolean eligible : new boolean[]{false, true})
                            network(patched, bound, dim, distance, eligible);
        }
        System.out.println("PASS " + args[0] + " 1024 Tesla lifecycles including original failure controls");
    }
}
