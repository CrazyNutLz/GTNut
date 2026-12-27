package nut.test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.World;
import static nut.test.IndustrialProbe.*;

/** Lab only. The supply fixture feeds public inventory/charge APIs. GT itself
 * controls matching, overclocking, energy drain, progress and every output. */
final class Factory {
    static final int WORLDS = 16, WIDTH = 128, STEP = 32, FIRST = 1268;
    static final long CAPACITY = 8192L * 64;
    final IndustrialProbe kit;
    final IndustrialProbe.Machine model;
    final World[] worlds = new World[WORLDS];
    final Cell[] all = new Cell[WORLDS * WIDTH];
    final boolean fresh;
    final Object feed, product;
    final int in, out;
    final Field count, cost, progress, maximum;
    final Method copy, isSame, take, charge, balance, timer;
    int ticks, eut;

    static void hooks() throws Exception {
        String[] targets = {"FindRecipeQuery", "RecipeMapBackend", "RecipeMapBackend", "lookup.GTRecipeLookupBranch",
                "lookup.GTRecipeLookup$SearchFrame", "lookup.GTRecipeLookup$RecipeIterator"};
        String[] names = {"find", "first", "order", "locate", "seek", "next"};
        StringBuilder flags = new StringBuilder();
        for (int i = 0; i < targets.length; ++i) {
            int n = 0;
            for (Method m : type("gregtech.api.recipe." + targets[i]).getDeclaredMethods())
                if (m.getName().contains("gtnut$" + names[i]) && !m.getName().contains("lambda$")) n++;
            require(n <= 1, "multiple recipe hooks");
            flags.append(n);
        }
        System.out.println("GTNutFactory hooks=" + flags);
    }

    Factory(IndustrialProbe kit, boolean fresh) throws Exception {
        this.kit = kit;
        this.fresh = fresh;
        model = kit.new Machine(kit.entryStack("Machine_IV_Compressor"));
        in = (Integer) get(model.prototype, "getInputSlot");
        out = (Integer) get(model.prototype, "getOutputSlot");
        Object map = get(model.prototype, "getRecipeMap");
        TreeMap<String, Object> options = new TreeMap<>();
        for (Object r : (Collection<?>) get(map, "getAllRecipes")) {
            if ((Integer) read(r, "mEUt") != 2 || (Integer) read(r, "mDuration") != 100) continue;
            Object[] a = (Object[]) read(r, "mInputs"), b = (Object[]) read(r, "mOutputs");
            if (a.length != 1 || b.length != 1 || a[0] == null || b[0] == null) continue;
            String x = kit.fingerprint(a), y = kit.fingerprint(b);
            if (x != null && y != null && x.endsWith("x4") && y.endsWith("x3")
                    && (Boolean) read(r, "mEnabled") && !(Boolean) read(r, "mFakeRecipe")
                    && (Boolean) read(r, "mCanBeBuffered")) options.put(x + "-" + y, r);
        }
        require(!options.isEmpty(), "missing IV dust compression");
        Object recipe = options.firstEntry().getValue();
        feed = get(((Object[]) read(recipe, "mInputs"))[0], "func_77946_l");
        product = get(((Object[]) read(recipe, "mOutputs"))[0], "func_77946_l");
        Class<?> impl = model.prototype.getClass(), base = type("gregtech.api.metatileentity.BaseMetaTileEntity");
        count = kit.stack.getField("field_77994_a");
        cost = impl.getField("mEUt");
        progress = impl.getField("mProgresstime");
        maximum = impl.getField("mMaxProgresstime");
        copy = kit.stack.getMethod("func_77946_l");
        isSame = kit.stack.getMethod("func_77969_a", kit.stack);
        take = base.getMethod("func_70298_a", int.class, int.class);
        charge = base.getMethod("increaseStoredEnergyUnits", long.class, boolean.class);
        balance = impl.getMethod("getEUVar");
        timer = base.getMethod("getTimer");
        System.out.println("GTNutFactory id=" + model.id + " recipe=" + options.firstKey()
                + " slots=" + in + "/" + out + " backend=" + get(map, "getBackend").getClass().getName());
    }

    int quantity(Object item, Object pattern) throws Exception {
        if (item == null) return 0;
        int n = count.getInt(item);
        require(n >= 1 && n <= 64 && (Boolean) isSame.invoke(item, pattern), "IV item changed");
        return n;
    }

    final class Cell {
        final Object tile, machine;
        final World world;
        long paid, clock, start;
        int supplied, extracted;

        Cell(World world, Object handle, int i) throws Exception {
            this.world = world;
            tile = model.at(handle, i & 15, 182, i >> 4, fresh, kit.east);
            machine = get(tile, "getMetaTileEntity");
            if (fresh) machine.getClass().getMethod("setMainFacing", kit.side).invoke(machine, kit.west);
            require((Long) get(tile, "getEUCapacity") == CAPACITY, "wrong IV buffer");
            clock = world.getFullTime();
            start = (Long) timer.invoke(tile);
            if (fresh) require(energy() == 0 && input() == 0 && output() == 0, "nonempty IV");
        }
        long energy() throws Exception { return (Long) balance.invoke(machine); }
        int input() throws Exception { return quantity(kit.slot.invoke(tile, in), feed); }
        int output() throws Exception { return quantity(kit.slot.invoke(tile, out), product); }

        void supply() throws Exception {
            int made = output();
            if (made > 0) {
                require(quantity(take.invoke(tile, out, made), product) == made, "bad output removal");
                extracted += made;
            }
            int queued = input();
            require(queued % 4 == 0, "broken IV batch");
            if (queued < 64) {
                Object next = copy.invoke(feed);
                count.setInt(next, 64);
                kit.set.invoke(tile, in, next);
                supplied += 64 - queued;
            }
            long extra = CAPACITY - energy();
            require(extra >= 0 && extra <= CAPACITY, "bad IV buffer");
            if (extra != 0) {
                require((Boolean) charge.invoke(tile, extra, false), "IV source refused");
                paid += extra;
            }
        }

        void check(StringBuilder note, int round) throws Exception {
            int queued = input(), held = output(), total = held + extracted;
            int cap = maximum.getInt(machine), at = progress.getInt(machine), rate = cost.getInt(machine);
            long eu = energy();
            long delta = (Long) timer.invoke(tile) - start;
            require(delta > 0 && (round != 1 ? delta == world.getFullTime() - clock
                    : Math.abs(delta - (world.getFullTime() - clock)) <= 1), "IV clock");
            clock = world.getFullTime();
            start += delta;
            require(eu >= 0 && eu <= CAPACITY && total % 3 == 0, "IV state");
            if (fresh) {
                if (cap > 0 && ticks == 0) { ticks = cap; eut = rate; }
                require(ticks > 0 && ticks <= 100 && eut > 0, "IV not started");
                require(at >= 0 && (cap == 0 ? at == 0 : at < cap && cap == ticks && rate == eut), "IV phase");
                require(supplied == queued + (total / 3 + (cap > 0 ? 1 : 0)) * 4, "IV material balance");
                require(paid - eu == ((long) total / 3 * ticks + at) * eut, "IV EU balance");
                require(total > 0 && (round != 1 || cap > 0), "IV production stalled");
            }
            if (round == 3 || !fresh) require(at == 0 && cap == 0 && queued == 0 && held > 0, "IV not settled");
            note.append(supplied).append('/').append(extracted).append('/').append(queued).append('/')
                .append(held).append('/').append(cap).append('/').append(at).append('/').append(rate)
                .append('/').append(paid).append('/').append(eu).append(';');
        }
    }

    void step(int tick) throws Exception {
        int d = tick - (fresh ? 490 : 180);
        if (d >= 0 && d < WORLDS) {
            World w = worlds[d] = Bukkit.getWorld("PERSONAL_DIM_" + (FIRST + d));
            require(w.getPlayers().isEmpty() && w.isChunkLoaded(0, 0), "IV fixture world");
            Object handle = get(w, "getHandle");
            for (int k = 0; k < WIDTH; k++) all[d * WIDTH + k] = new Cell(w, handle, k);
        }
        if (fresh && tick >= 900 && tick < 4484) {
            for (int k = (tick - 900) % STEP; k < all.length; k += STEP) all[k].supply();
        }
        for (int r = 0; r < 3; ++r) {
            int which = tick - (fresh ? (r == 0 ? 1440 : r == 1 ? 4440 : 5430) : 550 + r * 400);
            if (which < 0 || which >= WORLDS) continue;
            StringBuilder note = new StringBuilder();
            for (int k = 0; k < WIDTH; ++k) all[which * WIDTH + k].check(note, r + 1);
            System.out.println("GTNutIV d=" + which + " round=" + (r + 1) + " ticks=" + ticks + " eut=" + eut
                    + " snapshot=" + note);
        }
    }
}
