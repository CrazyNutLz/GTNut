package io.github.crazynutlz.gtnut.test;

import gregtech.api.metatileentity.BaseMetaTileEntity;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Random;

public final class HistoryChecks {
    private static final class Child extends BaseMetaTileEntity {}
    static volatile long signal;
    static final com.sun.management.ThreadMXBean THREADS =
        (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    static long bytes() {
        return THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
    }

    static void same(BaseMetaTileEntity a, BaseMetaTileEntity b, boolean live) {
        assert a.mAverageEUInputIndex == b.mAverageEUInputIndex;
        assert a.mAverageEUOutputIndex == b.mAverageEUOutputIndex;
        assert a.getAverageElectricInput() == b.getAverageElectricInput();
        assert a.getAverageElectricOutput() == b.getAverageElectricOutput();
        if (live) {
            assert Arrays.equals(a.mAverageEUInput, b.mAverageEUInput);
            assert Arrays.equals(a.mAverageEUOutput, b.mAverageEUOutput);
        } else {
            assert b.mAverageEUInput == null && b.mAverageEUOutput == null;
            assert a.getAverageElectricInput() == 0 && a.getAverageElectricOutput() == 0;
        }
    }

    static void write(BaseMetaTileEntity b, int kind, long v) {
        // GT invokes this exact helper before its four writes. No transfer
        // or machine callback is replaced by the patch under test.
        b.startMeter();
        if (kind == 0) b.mAverageEUInput[b.mAverageEUInputIndex] += v;
        else if (kind == 1) b.mAverageEUOutput[b.mAverageEUOutputIndex] += v;
        else {
            int i = b.mAverageEUOutputIndex;
            b.mAverageEUOutput[i] = (long) ((double) b.mAverageEUOutput[i] + (double) v * 0.625);
        }
    }

    static void verify(boolean enabled) {
        var r = new Random(0x4ab6e1);
        int n = 0;
        for (int q = 0; q < 2500; ++q) {
            boolean child = q % 17 == 0;
            BaseMetaTileEntity a = child ? new Child() : new BaseMetaTileEntity();
            BaseMetaTileEntity b = child ? new Child() : new BaseMetaTileEntity();
            a.mAverageEUInputIndex = b.mAverageEUInputIndex = q%5;
            a.mAverageEUOutputIndex = b.mAverageEUOutputIndex = q % 8 == 0 ? q/5%5 : q%5;
            int first = r.nextInt(144);
            if ((q % 23) == 0) first = 0;
            if (q % 19 == 0) first = 160;
            boolean used = a.mAverageEUInputIndex != a.mAverageEUOutputIndex;
            for (int tick = 0; tick < 128; ++tick) {
                for (int phase = 0; phase < 2; ++phase) {
                    if (phase == 1) {
                        a.originalupdateAvgEUIO();
                        b.tickAverages();
                    }
                    same(a,b,!enabled || child || used);
                    if (tick >= first && (tick > first || phase == (q&1))) {
                        int count = tick == first ? 1 : r.nextInt(5);
                        while (count-- > 0) {
                            int mode = r.nextInt(3);
                            long amount = tick % 23 == 0 ? 0 : r.nextLong();
                            write(a,mode,amount);
                            write(b,mode,amount);
                            used = true;
                            same(a,b,true);
                        }
                    }
                }
                n++;
            }
        }
        for (int q = 0; q < 5; ++q) {
            BaseMetaTileEntity a = new BaseMetaTileEntity();
            BaseMetaTileEntity b = new BaseMetaTileEntity();
            if (q == 0) a.mAverageEUOutput = b.mAverageEUOutput = new long[]{6};
            if (q == 1) a.mAverageEUInputIndex = b.mAverageEUInputIndex = 12;
            if (q == 2) a.mAverageEUOutputIndex = b.mAverageEUOutputIndex = -1;
            if (q == 3) {
                a.mAverageEUOutput = new long[]{8,1,4}; b.mAverageEUOutput = a.mAverageEUOutput.clone();
                a.mAverageEUInput = new long[]{6,7}; b.mAverageEUInput = a.mAverageEUInput.clone();
            }
            if (q == 4) a.mAverageEUInputIndex = b.mAverageEUInputIndex = -3;
            Class<?> x = null, y = null;
            try { a.originalupdateAvgEUIO(); } catch (RuntimeException ex) { x = ex.getClass(); }
            try { b.tickAverages(); } catch (RuntimeException ex) { y = ex.getClass(); }
            assert x == y;
            same(a,b,true);
        }
        System.out.println("PASS " + n + " average history ticks, staggered writes, overflow, child and invalid states");
    }

    static volatile byte[][] pads;
    static int cursor;

    static BaseMetaTileEntity[][] paired(int n, int rate, boolean shuffle) {
        var batch = new BaseMetaTileEntity[2][n];
        for (int i = 0; i < n; i++) {
            for (int j=0; j<2; ++j) {
                var b = batch[(i+j)&1][i] = new BaseMetaTileEntity();
                if (pads != null) pads[cursor++] = new byte[1024+i%400];
                if ((i*13)%100 < rate) write(b, i&1, i);
                b.mAverageEUInputIndex = b.mAverageEUOutputIndex = i%5;
            }
        }
        for (var arm : batch)
            if (shuffle) java.util.Collections.shuffle(Arrays.asList(arm),new Random(5500));
        return batch;
    }

    static long before(BaseMetaTileEntity[] set, int reps) {
        long t = System.nanoTime();
        for (int i=0; i<reps; ++i) for (var b : set) b.originalupdateAvgEUIO();
        return System.nanoTime()-t;
    }

    static long after(BaseMetaTileEntity[] set, int reps) {
        long t = System.nanoTime();
        for (int i=0; i<reps; ++i) for (var b : set) b.tickAverages();
        return System.nanoTime()-t;
    }

    static void bench() {
        var warm = paired(500,70,false)[0];
        for (int k=0;k<20000;k++) { before(warm,1); after(warm,1); }
        for (int count : new int[]{1024,32768,32769}) {
            for (boolean shuffle : new boolean[]{false,true}) {
                for (int rate : new int[]{50,0,10,90,100}) {
                    pads = count == 32769 ? new byte[2*count][] : null;
                    cursor = 0;
                    var arms = paired(count,rate,shuffle);
                    var a = arms[0];
                    var b = arms[1];
                    int reps = (262144+8)/count;
                    long st = bytes();
                    before(a,1);
                    long al = bytes();
                    after(b,1);
                    long bl = bytes();
                    System.out.println("init-" + count + "-" + shuffle + "-" + rate + " " + (al-st) + " " + (bl-al));
                    for(int trial=-12;trial<24;trial++) {
                        boolean first = ((trial ^ (trial >>> 1)) & 1) == 0;
                        long start = bytes();
                        long t1 = first ? before(a,reps) : after(b,reps);
                        long mid = bytes();
                        long t2 = first ? after(b,reps) : before(a,reps);
                        long end = bytes();
                        signal = a[0].mAverageEUInputIndex + b[0].mAverageEUOutputIndex;
                        if(trial >= 0) System.out.println("avg-" + count + "-" + shuffle + "-" + rate
                                + " " + (first ? t1 : t2) + " " + (first ? t2 : t1) + " " + (mid-start) + " " + (end-mid));
                    }
                }
            }
        }
    }

    public static void main(String[] args) {
        verify(Boolean.parseBoolean(args[0]));
        if (args.length > 1) bench();
    }
}
