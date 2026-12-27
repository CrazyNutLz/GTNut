package io.github.crazynutlz.gtnut.test;

import gregtech.api.recipe.FindRecipeQuery;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.maps.FurnaceBackend;
import gregtech.api.util.GTRecipe;
import io.github.crazynutlz.gtnut.RecipeStep;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

public final class RecipeChecks {
    static final class Custom extends RecipeMapBackend {
        @Override protected GTRecipe modifyFoundRecipe(GTRecipe recipe, ItemStack[] items, FluidStack[] fluids,
                                                        ItemStack special) {
            GTRecipe.note("O");
            return null;
        }
        @Override protected GTRecipe findFallback(ItemStack[] items, FluidStack[] fluids, ItemStack special) {
            GTRecipe.note("B");
            return fallback;
        }
        GTRecipe fallback;
    }

    static final class Stop extends RuntimeException {}

    static final class Scene {
        final Random random;
        final RecipeMapBackend backend;
        final RecipeMap<RecipeMapBackend> map;
        final FindRecipeQuery query;
        final GTRecipe[] recipes = new GTRecipe[9];
        final ItemStack stack = new ItemStack();
        final FluidStack liquid = new FluidStack();
        final int index;

        Scene(int number, boolean patched) {
            random = new Random(14483L * number + 87316676401L);
            int mode = number % 15;
            backend = mode == 0 ? new Custom() : mode == 1 ? new FurnaceBackend() : new RecipeMapBackend();
            map = new RecipeMap<>(backend);
            query = new FindRecipeQuery(map);
            if (number % 59 != 1) backend.recipesByCategory.put(null, Collections.emptyList());
            backend.properties.minItemInputs = number % 7 == 3 ? 2 : number % 5 == 3 ? 1 : 0;
            backend.properties.minFluidInputs = number % 13 == 2 ? 3 : number % 11 == 4 ? 1 : 0;
            backend.properties.specialSlotSensitive = number % 5 == 0;
            backend.hashValue = random.nextInt();
            index = Math.floorMod(backend.hashValue, 256);
            for (int i = 0; i < recipes.length; i++) {
                var r = recipes[i] = new GTRecipe(i == 7 ? random.nextInt(3) : i);
                r.mSpecialItems = random.nextBoolean() ? stack : null;
                r.mCanBeBuffered = random.nextInt(4) != 2;
                r.mEnabled = random.nextInt(6) != 2;
                r.mFakeRecipe = random.nextInt(6) == 2;
                r.mEUt = random.nextInt(128) - 8;
                r.accepted = random.nextInt(4);
            }
            if (backend instanceof Custom c) c.fallback = recipes[6];
            backend.cacheMap[index] = number % 7 == 0 ? null : recipes[random.nextInt(3)];
            backend.results = new GTRecipe[random.nextInt(16)];
            Arrays.setAll(backend.results, i -> recipes[random.nextInt(recipes.length)]);
            map.amps = new int[]{0, 1, 2, 4, Integer.MAX_VALUE}[random.nextInt(5)];
            if (number % 11 != 3) query.items(stack, random.nextBoolean() ? stack : null);
            if (number % 9 != 5) query.fluids(random.nextBoolean() ? liquid : null, liquid);
            query.specialSlot(number % 3 == 0 ? stack : null);
            query.voltage(new long[]{1L, 8L, 32L, 128L, Long.MIN_VALUE, Long.MAX_VALUE}[random.nextInt(6)]);
            query.caching(number % 2 == 0).notUnificated(number % 17 == 8).dontCheckStackSizes(number % 3 == 0);
            if (number % 23 != 3) query.cachedRecipe(recipes[0]);
            query.filter((java.util.function.Predicate<GTRecipe>) r -> {
                GTRecipe.note("P" + r.key);
                if (number % 19 == 8) throw new Stop();
                if (number % 11 == 1) query.items(stack).fluids(liquid).caching(true);
                if (number % 23 == 7) {
                    var nested = new FindRecipeQuery(map).cachedRecipe(recipes[8]).items(stack).voltage(128);
                    GTRecipe.note("R" + which(patched ? nested.find() : nested.originalFind()));
                }
                return (r.key + number) % 4 != 2;
            });
            if (number % 17 == 2) recipes[0].effect = () -> { throw new Stop(); };
            if (number % 7 == 2) recipes[1].effect = () -> {
                query.voltage(33).cachedRecipe(recipes[2]);
                backend.cacheMap[index] = recipes[4];
            };
        }

        int which(GTRecipe recipe) {
            if (recipe == null) return -1;
            for (int i = 0; i < recipes.length; ++i) if (recipes[i] == recipe) return i;
            throw new AssertionError("lost identity");
        }

        String run(boolean patched) {
            GTRecipe.trace = new StringBuilder();
            for (int i = 0; i < 3; ++i) {
                try {
                    int result = which(patched ? query.find() : query.originalFind());
                    GTRecipe.note("=" + result);
                } catch (Stop expected) { GTRecipe.note("!"); }
                for (int k = 0; k < backend.cacheMap.length; ++k)
                    if (backend.cacheMap[k] != null) GTRecipe.note("C" + k + "/" + which(backend.cacheMap[k]));
                GTRecipe.note(";");
                recipes[i].mEnabled = !recipes[i].mEnabled;
                query.fluids(liquid, liquid, liquid).voltage(80);
            }
            String result = GTRecipe.trace.toString();
            GTRecipe.trace = null;
            return result;
        }
    }

    private static volatile int total;

    static void measure(String kind, int round) {
        var mx = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        FindRecipeQuery[] lookups = new FindRecipeQuery[128];
        for (int i = 0; i < lookups.length; i++) {
            int variant = kind.equals("mix") ? i % 5 : 0;
            var b = kind.equals("furnace") || variant == 4 ? new FurnaceBackend() : new RecipeMapBackend();
            b.recipesByCategory.put(null, Collections.emptyList());
            var memo = new GTRecipe(i);
            var next = new GTRecipe(i + 1);
            if (kind.equals("miss") || kind.equals("map") || variant == 2) memo.accepted = 0;
            if (kind.equals("map") || variant == 2) b.cacheMap[0] = next;
            b.results = new GTRecipe[]{memo, next};
            var q = new FindRecipeQuery(new RecipeMap<>(b)).items(new ItemStack()).fluids(new FluidStack())
                    .cachedRecipe(variant == 3 ? null : memo).voltage(32);
            lookups[i] = q;
        }
        int steps = 16000;
        double[][] ns = new double[2][11], bytes = new double[2][11];
        long id = Thread.currentThread().getId();
        for (int k = -9; k < 11; ++k) {
            int same = -1;
            for (int side = 0; side < 2; ++side) {
                int chosen = (round + side + k) & 1;
                int n = 0;
                long a = mx.getThreadAllocatedBytes(id);
                long start = System.nanoTime();
                for (int i = 0; i < steps; ++i) {
                    var q = lookups[i & 127];
                    var hit = chosen == 0 ? q.originalFind() : q.find();
                    n += hit.key;
                }
                long span = System.nanoTime() - start;
                long b = mx.getThreadAllocatedBytes(id);
                total = n;
                if (same != -1 && n != same) throw new AssertionError("bench mismatch");
                same = n;
                if (k >= 0) {
                    ns[chosen][k] = (double) span / steps;
                    bytes[chosen][k] = (double) (b - a) / steps;
                }
            }
        }
        for (var row : ns) Arrays.sort(row);
        for (var row : bytes) Arrays.sort(row);
        System.out.printf(java.util.Locale.ROOT, "lookup %s median ns %.1f / %.1f B %.1f / %.1f%n",
                kind, ns[0][5], ns[1][5], bytes[0][5], bytes[1][5]);
    }

    public static void main(String[] args) {
        boolean active = Boolean.parseBoolean(args[0]);
        assert (new RecipeMapBackend() instanceof RecipeStep) == active;
        assert ((Object) new FindRecipeQuery(new RecipeMap<>(new RecipeMapBackend())) instanceof RecipeStep.Request) == active;
        for (int test = 0; test < 20000; ++test) {
            String a = new Scene(test, false).run(false), b = new Scene(test, true).run(true);
            if (!a.equals(b)) throw new AssertionError("recipe " + test + "\n" + a + "\n" + b);
        }
        for (int round = 0; round < Integer.parseInt(args[1]); ++round) {
            for (String which : new String[]{"mix", "hit", "map", "miss", "furnace"}) measure(which, round);
        }
        System.out.println("PASS 60000 paired recipe lookups, distinct order, overwrite, nulls, nested filters and cache writes");
    }
}
