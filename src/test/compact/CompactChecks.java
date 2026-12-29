import java.lang.management.ManagementFactory;
import java.util.*;
import net.minecraft.item.ItemStack;
import gregtech.api.interfaces.item.ItemStackSizeCalculator;
import io.github.crazynutlz.gtnut.CompactRange;

public final class CompactChecks {
    static final class Observable extends AbstractList<ItemStack> implements RandomAccess {
        long events;
        final ItemStack[] data;
        Observable(ItemStack[] data) { this.data = data; }
        public int size() { return data.length; }
        public ItemStack get(int index) { events = events * 257 + index; return data[index]; }
        public ItemStack set(int index, ItemStack value) {
            events = events * 263 + index;
            ItemStack old = data[index];
            data[index] = value;
            return old;
        }
    }

    static void check(int seed, int n, boolean custom) {
        Random r = new Random(seed);
        int lo = seed % 4, hi = n + lo;
        ItemStack[][] data = new ItemStack[2][hi + 2];
        for (int i = 0; i < data[0].length; ++i) {
            if (i >= lo && i < hi && (seed % 7 == 0 ? i < lo + n / 2 : r.nextInt(6) < seed % 6)) continue;
            int key = seed % 4 == 1 ? i : r.nextInt(Math.max(n / 6, 1));
            int limit = 1 << (key % 7);
            int size = 1 + r.nextInt(limit);
            for (var a : data) a[i] = new ItemStack(i, key, size, limit);
        }
        var a = data[0];
        var b = data[1];
        var before = b.clone();
        var one = new Observable(a);
        var two = new Observable(b);
        ItemStack.calls = 0;
        boolean x = Control.compactInventory(custom ? one : Arrays.asList(a), lo, hi);
        long calls = ItemStack.calls;
        ItemStack.calls = 0;
        boolean y = Candidate.compactInventory(custom ? two : Arrays.asList(b), lo, hi);
        if (x != y || calls != ItemStack.calls || one.events != two.events) throw new AssertionError(seed + ": callbacks");
        for (int j = 0; j < a.length; j++) {
            if (a[j] == null ? b[j] != null : b[j] != before[a[j].id] || a[j].field_77994_a != b[j].field_77994_a) {
                throw new AssertionError(seed + ": " + j);
            }
        }
    }

    static volatile int sink;
    static void bench(int n, int mode, boolean warm) {
        var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        ItemStack[] origin = new ItemStack[n+1], copy = origin.clone();
        for (int j = 0; j < n; j++) {
            if (mode == 0 && j < n / 2 || mode == 1 && (j & 1) == 1 || mode == 3) continue;
            origin[j] = new ItemStack(j, j, 1, 64);
        }
        int reps = (warm ? 60000 : 180000) / n;
        for (int round = -5; round < (warm ? 0 : 11); round++) for (int i = 0; i < 2; ++i) {
            int which = (i + round) & 1;
            long bytes = bean.getCurrentThreadAllocatedBytes(), time = System.nanoTime();
            int s = 0;
            for (int j = 0; j < reps; j++) {
                System.arraycopy(origin, 0, copy, 0, n);
                if (which == 0 ? Control.compactInventory(Arrays.asList(copy), 0, n)
                        : Candidate.compactInventory(Arrays.asList(copy), 0, n)) s++;
            }
            time = System.nanoTime() - time;
            bytes = bean.getCurrentThreadAllocatedBytes() - bytes;
            sink = s;
            if (round >= 0) System.out.printf("PAIR bus%d-%d %d %d %d %d%n", n, mode, round, which, time/reps, bytes/reps);
        }
    }

    public static void main(String[] args) {
        var sample = new ItemStack[82];
        ItemStackSizeCalculator rules = (i, stack) -> stack.func_77976_d();
        var stock = Arrays.asList(sample);
        assert CompactRange.wrap(stock, stock.subList(0, 81), 0, 81, rules) == rules;
        sample[80] = new ItemStack(80, 80, 1, 64);
        assert CompactRange.wrap(stock, stock.subList(0, 81), 0, 81, rules) instanceof CompactRange;
        assert CompactRange.wrap(stock, new Observable(sample), 0, 81, rules) == rules;
        assert CompactRange.wrap(new Observable(sample), stock.subList(0, 81), 0, 81, rules) == rules;
        Control.slotsSupplier = ThreadLocal.withInitial(LinkedHashMap::new);
        Candidate.slotsSupplier = ThreadLocal.withInitial(LinkedHashMap::new);
        int pairs = 0;
        for (int n : new int[]{0, 1, 4, 16, 24, 25, 36, 64, 81, 121, 196, 256}) {
            for (int seed = 0; seed < 256; seed++) {
                check(seed, n, false);
                check(seed, n, true);
                pairs += 2;
            }
        }
        System.out.println("PASS " + pairs + " paired compact calls including references, bounds, counts and getter/setter order");
        if (args.length != 0) for (int round = 0; round < 7; ++round)
            for (int n : new int[]{25, 81, 196}) for (int mode = 0; mode < 4; mode++) bench(n, mode, round < 6);
    }
}
