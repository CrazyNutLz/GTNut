package gregtech.common.covers;

public class Cover {
    public int mask;
    public boolean letsEnergyIn() { return (mask & 1) == 0; }
    public boolean letsEnergyOut() { return (mask & 2) == 0; }
    public long events;
    public boolean letsItemsIn(int i) {
        events = events * 31 + i * 3 + 1;
        return (mask & (1 << i)) != 0;
    }
    public boolean letsItemsOut(int i) {
        events = events * 31 + i * 3 + 2;
        return (mask & (1 << (i + 8))) != 0;
    }
}
