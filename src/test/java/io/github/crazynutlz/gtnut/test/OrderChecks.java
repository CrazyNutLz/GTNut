package io.github.crazynutlz.gtnut.test;

import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.lookup.*;
import gregtech.api.util.GTRecipe;
import io.github.crazynutlz.gtnut.IngredientOrder;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import java.util.*;

public final class OrderChecks {
    static final class External extends GTRecipeLookupIngredient {
        External() { super(5); }
        protected boolean equalsSameClass(GTRecipeLookupIngredient other) { return this == other; }
    }

    static GTRecipeLookupIngredient key(int id) { return new GTOreDictLookupIngredient(id); }

    static void add(List<GTRecipeLookupIngredient> order, GTRecipeLookupIngredient ingredient) {
        if (!order.contains(ingredient)) order.add(ingredient);
    }

    static Object inspect(Object object, String name) throws Exception {
        var f = object.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(object);
    }

    private static int pairedFailures;
    static void paired(int width, Random random, int run) throws Exception {
        var tree = new GTRecipeLookup();
        var normal = new ArrayList<GTRecipeLookupIngredient>();
        var fast = new IngredientOrder();
        var pool = new ArrayList<Integer>();
        for (int i = 0; i < width; i++) pool.add(i * (run % 3 == 0 ? 8192 : 1) - 1);
        Collections.shuffle(pool, random);
        for (int value : pool) {
            var actual = key(value);
            add(normal, actual);
            add(fast, actual);
            for (int j = random.nextInt(4); j > 0; j--) {
                assert normal.contains(key(value)) && fast.contains(key(value));
                assert normal.contains(key(~value)) == fast.contains(key(~value));
                add(fast, key(value));
            }
        }
        if (run % 17 == 0) {
            var custom = new External();
            add(normal, custom);
            add(fast, custom);
        }
        assert fast.size() == normal.size();
        for (int k = 0; k < fast.size(); k++) assert fast.get(k) == normal.get(k);
        if (!pool.isEmpty()) for (int k = 0; k < 30; k++) {
            var path = new ArrayList<List<GTRecipeLookupIngredient>>();
            int depth = 1 + random.nextInt(5);
            for (int d = 0; d < depth; ++d) {
                int n = d == 0 && run % 2 == 0 ? Math.min(width, 2) : width;
                var a = key(pool.get(random.nextInt(n)));
                var b = key(random.nextBoolean() ? pool.get(random.nextInt(n)) : Integer.MIN_VALUE + k);
                path.add(d == 1 && random.nextBoolean() ? List.of(a, b) : List.of(a));
            }
            tree.add(new GTRecipe(k * 2), path);
            if (k % 3 == 1) tree.add(new GTRecipe(k * 2 + 1), path);
        }
        Iterator<GTRecipe> a = tree.iterator(normal), b = tree.iterator(fast);
        boolean indexed = width >= 24 && width <= 16384 && run % 17 != 0;
        assert (inspect(b, "gtnut$view") != null) == indexed : width + "/" + run + " expected " + indexed;
        assert inspect(a, "gtnut$view") == null;
        if (indexed) {
            Object first = ((Deque<?>) inspect(b, "stack")).peek();
            assert inspect(first, "gtnut$branch") != null;
        }
        int count = 0;
        for (;;) {
            boolean any;
            try { any = a.hasNext(); }
            catch (ConcurrentModificationException changed) {
                try {
                    b.hasNext();
                    throw new AssertionError("lost concurrent change");
                } catch (ConcurrentModificationException same) {
                    pairedFailures++;
                    return;
                }
            }
            if (random.nextBoolean()) assert b.hasNext() == any;
            if (!any) break;
            assert a.next() == b.next() : "order " + width + "/" + run;
            if (++count == 3 && !pool.isEmpty()) {
                var late = key(pool.get(width - 1));
                tree.add(new GTRecipe(13000), List.of(List.of(late)));
            }
        }
        assert !b.hasNext();
        try { b.next(); throw new AssertionError(); } catch (NoSuchElementException expected) {}
    }

    static final class Matrix {
        final RecipeMapBackend model = new RecipeMapBackend();
        final ItemStack[] items = new ItemStack[0];
        final FluidStack[] inputs;

        Matrix(int width, boolean sparse) {
            model.recipeLookup = new GTRecipeLookup();
            inputs = new FluidStack[width * 2 + 2];
            for (int i = 0; i < width; i++) {
                var stack = new FluidStack();
                inputs[i] = inputs[width * 2 - i - 1] = stack;
            }
            inputs[width * 2] = new FluidStack(null);
            for (int i = 0; i < width; i++) {
                var first = new GTFluidLookupIngredient(inputs[i]);
                var second = new GTFluidLookupIngredient(inputs[(i + width / 2) % width]);
                var absent = new GTFluidLookupIngredient(new Fluid());
                model.recipeLookup.add(new GTRecipe(i), sparse ?
                        List.of(List.of(first), List.of(second), List.of(absent)) : List.of(List.of(first)));
            }
            if (width != 0) model.recipeLookup.add(new GTRecipe(width),
                    List.of(List.of(new GTFluidLookupIngredient(inputs[0]))));
        }

        int walk(boolean fast) {
            var it = (fast ? model.lookupCandidateStream(items, inputs) : model.originalLookup(items, inputs)).iterator();
            int h = 123;
            while (it.hasNext()) h = 17 * h + it.next().key;
            return h;
        }
    }

    static volatile int sink;
    static void bench(int width, boolean sparse, int round) {
        Matrix m = new Matrix(width, sparse);
        var mx = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().getId();
        int calls = Math.max(20, 10000 / width);
        double[][] ns = new double[2][11], bytes = new double[2][11];
        for (int i = -12; i < 11; ++i) {
            for (int j = 0; j < 2; ++j) {
                int method = (i + j + round) & 1;
                long initial = mx.getThreadAllocatedBytes(id), start = System.nanoTime();
                int result = 0;
                for (int k = 0; k < calls; ++k) result += m.walk(method > 0);
                long took = System.nanoTime() - start, allocated = mx.getThreadAllocatedBytes(id) - initial;
                if (i >= 0) {
                    ns[method][i] = (double) took / calls;
                    bytes[method][i] = (double) allocated / calls;
                }
                sink = result;
            }
        }
        for (var row : ns) Arrays.sort(row);
        for (var row : bytes) Arrays.sort(row);
        System.out.printf(Locale.ROOT, "walk %s %d median ns %.1f / %.1f B %.1f / %.1f%n",
                sparse ? "branch" : "flat", width, ns[0][5], ns[1][5], bytes[0][5], bytes[1][5]);
    }

    public static void main(String[] args) throws Exception {
        Random rng = new Random(991122);
        int[] widths = {0, 1, 8, 16, 23, 24, 25, 31, 32, 33, 64, 128, 257};
        for (int i = 0; i < 2600; i++) paired(widths[i % widths.length], rng, i);
        paired(16384, rng, 1);
        paired(16385, rng, 2);
        for (int width : widths) for (boolean sparse : new boolean[]{true, false}) {
            Matrix grid = new Matrix(width, sparse);
            assert grid.walk(false) == grid.walk(true);
        }
        var first = new IngredientOrder();
        for (int i = 0; i < 32; i++) add(first, key(i));
        var reversed = new ArrayList<GTRecipeLookupIngredient>(first);
        Collections.reverse(reversed);
        assert first.handOff(reversed) == null;
        assert first.handOff(reversed.subList(0, 16)) == null;
        assert pairedFailures > 0;
        System.out.println("paired mutation failures " + pairedFailures);
        for (int round = 0; round < Integer.parseInt(args[0]); ++round)
            for (boolean sparse : new boolean[]{true, false})
                for (int width : new int[]{8, 16, 32, 64, 128, 256, 512})
                    bench(width, sparse, round);
        System.out.println("PASS 2602 actual recipe trees and 26 backend enumerations, both branch forms, first identities, exhaustion");
    }
}
