package gregtech.api.graphs.paths;

public class PowerNodePath extends NodePath {
    public long loss, volts, amps, events;
    public long getLoss() { return loss; }
    public void applyVoltage(long voltage, boolean consumer) {
        volts = voltage;
        events = events * 37 + voltage * 2 + (consumer ? 1 : 0);
    }
    public void addAmps(long amount) {
        amps += amount;
        events = events * 41 + amount;
    }
}
