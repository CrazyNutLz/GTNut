package io.github.crazynutlz.gtnut.test;

import gregtech.api.metatileentity.BaseMetaTileEntity;
import java.util.Arrays;
import java.util.Random;
import net.minecraftforge.common.util.ForgeDirection;

public final class HistoryChecks {
    static final Random RNG = new Random(718234517L);
    static final ForgeDirection SIDE = ForgeDirection.UP;
    static int compared;

    static void assertEqual(BaseMetaTileEntity a, BaseMetaTileEntity b) {
        assert Arrays.equals(a.mAverageEUInput, b.mAverageEUInput);
        assert Arrays.equals(a.mAverageEUOutput, b.mAverageEUOutput);
        assert a.mAverageEUInputIndex == b.mAverageEUInputIndex;
        assert a.mAverageEUOutputIndex == b.mAverageEUOutputIndex;
        assert a.getAverageElectricInput() == b.getAverageElectricInput();
        assert a.getAverageElectricOutput() == b.getAverageElectricOutput();
        compared++;
    }

    static void run(int initial, int p) {
        BaseMetaTileEntity a = new BaseMetaTileEntity(), b = new BaseMetaTileEntity();
        a.mAverageEUInputIndex = b.mAverageEUInputIndex = initial;
        a.mAverageEUOutputIndex = b.mAverageEUOutputIndex = (initial + 2) % 5;
        for (int t = 0; t < 12000; ++t) {
            if (t % 997 == 990) {
                // Rebind arrays with pre-existing history as well as sizes outside GT's default.
                int n = RNG.nextBoolean() ? 5 : 7;
                long[] v = new long[n];
                for (int j = 0; j < n; j++) v[j] = RNG.nextLong();
                a.mAverageEUInput = v.clone();
                b.mAverageEUInput = v.clone();
                a.mAverageEUOutput = v.clone();
                b.mAverageEUOutput = v.clone();
                a.mAverageEUInputIndex = b.mAverageEUInputIndex = 0;
                a.mAverageEUOutputIndex = b.mAverageEUOutputIndex = 0;
            }
            if (t % 433 == 72) a.mAverageEUInput = b.mAverageEUInput = null;
            a.beforeupdateEntityProfiled();
            b.updateEntityProfiled();
            assertEqual(a, b);
            int moves = RNG.nextInt(100) < p ? RNG.nextInt(9) + 1 : 0;
            for (int k = 0; k < moves; k++) {
                long amount = k % 3 == 2 ? RNG.nextLong() : k % 3 == 1 ? 0 : 32;
                int amps = RNG.nextInt(65);
                switch (RNG.nextInt(4)) {
                    case 0 -> {
                        a.beforeinjectEnergyUnits(SIDE, amount, amps);
                        b.injectEnergyUnits(SIDE, amount, amps);
                    }
                    case 1 -> {
                        a.beforedrainEnergyUnits(SIDE, amount, amps);
                        b.drainEnergyUnits(SIDE, amount, amps);
                    }
                    case 2 -> {
                        double x = k % 2 == 0 ? amount + 0.75 : Double.longBitsToDouble(amount);
                        a.beforedrawEnergy(x);
                        b.drawEnergy(x);
                    }
                    case 3 -> {
                        a.fixtureEu = b.fixtureEu = amount;
                        a.beforehandleEUOutput();
                        b.handleEUOutput();
                    }
                }
                assertEqual(a, b);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        for (int p : new int[]{0, 1, 10, 50, 100}) for (int i = 0; i < 5; i++) run(i, p);
        var a = new BaseMetaTileEntity();
        var b = new BaseMetaTileEntity();
        for (int i = 0; i < 8; i++) {
            a.beforeupdateEntityProfiled();
            b.updateEntityProfiled();
        }
        a.beforedrawEnergy(123.5);
        Thread foreign = new Thread(() -> b.drawEnergy(123.5));
        foreign.start();
        foreign.join();
        for (int i = 0; i < 20; i++) {
            a.beforeupdateEntityProfiled();
            b.updateEntityProfiled();
            assertEqual(a, b);
        }
        System.out.println("PASS " + compared + " history array, index and GT meter checks");
    }
}
