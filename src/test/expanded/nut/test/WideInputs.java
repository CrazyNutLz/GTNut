package nut.test;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Stream;
import static nut.test.IndustrialProbe.*;

/** Diagnostic phase outside the production timing window. It uses fresh
 * findAll requests and copies of registered inputs. No consumption or recipe edits. */
final class WideInputs {
    final IndustrialProbe kit;
    final Object map, outputs[] = new Object[65536];
    final Method query, items, all;
    final Object[][] inventories = new Object[4][];
    final String[] original = new String[4];
    final Object[][] known = new Object[4][];
    final long[][] samples = new long[4][96];
    final int[] sizes = {16, 64, 128, 256};

    WideInputs(IndustrialProbe kit) throws Exception {
        this.kit = kit;
        map = field(type("gregtech.api.recipe.RecipeMaps"), "assemblerRecipes");
        query = map.getClass().getMethod("findRecipeQuery");
        Class<?> builder = query.getReturnType();
        items = builder.getMethod("items", Array.newInstance(kit.stack, 0).getClass());
        all = builder.getMethod("findAll");
        TreeMap<Long, Object> different = new TreeMap<>();
        TreeMap<String, Object[]> anchor = new TreeMap<>();
        Method tags = kit.stack.getMethod("func_77942_o"), damage = kit.stack.getMethod("func_77960_j");
        Method getItem = kit.stack.getMethod("func_77973_b"), id = kit.item.getMethod("func_150891_b", kit.item);
        for (Object r : (Collection<?>) get(map, "getAllRecipes")) {
            Object[] a = (Object[]) read(r, "mInputs");
            if (a == null) continue;
            boolean plain = true;
            StringBuilder key = new StringBuilder();
            for (Object v : a) {
                if (v == null || (Boolean) tags.invoke(v)) { plain = false; continue; }
                int meta = (Integer) damage.invoke(v);
                int code = (Integer) id.invoke(null, getItem.invoke(v));
                if (meta < 0 || meta >= 32767 || code <= 0) { plain = false; continue; }
                long pair = ((long) code << 32) | meta;
                different.put(pair, v);
                key.append(pair).append('.');
            }
            if (plain && a.length >= 2 && a.length <= 5 && ((Object[]) read(r, "mFluidInputs")).length == 0
                    && (Boolean) read(r, "mEnabled") && !(Boolean) read(r, "mFakeRecipe"))
                anchor.put(key.toString(), a);
        }
        require(!anchor.isEmpty() && different.size() >= 256, "incomplete assembler input corpus");
        List<Object> pool = new ArrayList<>(different.values());
        Collections.shuffle(pool, new Random(525128));
        Object[] kept = anchor.firstEntry().getValue();
        for (int i = 0; i < sizes.length; ++i) {
            Object[] values = inventories[i] = (Object[]) Array.newInstance(kit.stack, sizes[i]);
            for (int j = 0; j < values.length; ++j) {
                values[j] = get(j < kept.length ? kept[j] : pool.get(j), "func_77946_l");
                kit.stack.getField("field_77994_a").setInt(values[j], 64);
            }
            original[i] = kit.fingerprint(values);
        }
        System.out.println("GTNutWide pool=" + pool.size() + " keys=" + kit.fingerprint(inventories[3]));
    }

    private String signature(Object recipe) throws Exception {
        return kit.fingerprint((Object[]) read(recipe, "mInputs")) + ">"
                + kit.fingerprint((Object[]) read(recipe, "mOutputs")) + "/"
                + read(recipe, "mEUt") + "/" + read(recipe, "mDuration");
    }

    void run(int n) throws Exception {
        int phase = n % 4, round = n / 4;
        long before = System.nanoTime();
        Object q = items.invoke(query.invoke(map), (Object) inventories[phase]);
        Iterator<?> it = ((Stream<?>) all.invoke(q)).iterator();
        int count = 0;
        while (it.hasNext()) outputs[count++] = it.next();
        long elapsed = System.nanoTime() - before;
        if (round == 0) {
            known[phase] = Arrays.copyOf(outputs, count);
            StringBuilder order = new StringBuilder();
            for (Object r : known[phase]) order.append(signature(r)).append(';');
            System.out.println("GTNutWide width=" + sizes[phase] + " results=" + count + " order=" + order);
        }
        require(count == known[phase].length, "variable match count");
        for (int i = 0; i < count; i++)
            require(outputs[i] == known[phase][i] || signature(outputs[i]).equals(signature(known[phase][i])),
                    "assembler order");
        if (round >= 32) samples[phase][round - 32] = elapsed;
        if (round == 127) {
            require(original[phase].equals(kit.fingerprint(inventories[phase])), "query input mutation");
            System.out.println("GTNutWide width=" + sizes[phase] + " ns=" + Arrays.toString(samples[phase]));
        }
    }
}
