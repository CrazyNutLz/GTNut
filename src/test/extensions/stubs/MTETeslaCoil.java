package tectech.thing.metaTileEntity.single;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;
import com.gtnewhorizon.structurelib.util.Vec3Impl;
import gregtech.api.metatileentity.implementations.MTEBasicBatteryBuffer;
import tectech.mechanics.spark.ThaumSpark;
import tectech.mechanics.tesla.*;
import java.util.HashSet;

public class MTETeslaCoil extends MTEBasicBatteryBuffer implements ITeslaConnectable {
    public boolean receiver;
    private int transferRadius = 20;
    private final Multimap<Integer, ITeslaConnectableSimple> targets = ArrayListMultimap.create();
    private final HashSet<ThaumSpark> sparks = new HashSet<>();
    public Multimap<Integer, ITeslaConnectableSimple> getTeslaNodeMap() { return targets; }
    public HashSet<ThaumSpark> getSparkList() { return sparks; }
    public byte getTeslaTransmissionCapability() { throw new AssertionError(); }
    public byte getTeslaReceptionCapability() { return 1; }
    public int getTeslaTransmissionRange() { return 20; }
    public boolean isOverdriveEnabled() { return false; }
    public int getTeslaEnergyLossPerBlock() { return 1; }
    public float getTeslaOverdriveLossCoefficient() { return 0; }
    public long getTeslaOutputVoltage() { return 32; }
    public long getTeslaOutputCurrent() { return 1; }
    public boolean teslaDrainEnergy(long amount) { energy -= amount; return true; }
    public boolean teslaInjectEnergy(long amount) { energy += amount; return true; }
    public float getTeslaReceptionCoefficient() { return 1; }
    public boolean isTeslaReadyToReceive() { return receiver; }
    public long getTeslaStoredEnergy() { return energy; }
    public Vec3Impl getTeslaPosition() { throw new AssertionError(); }
    public Integer getTeslaDimension() { throw new AssertionError(); }
}
