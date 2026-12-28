package io.github.crazynutlz.gtnut;

import gregtech.api.recipe.lookup.GTFluidLookupIngredient;
import gregtech.api.recipe.lookup.GTItemDataLookupIngredient;
import gregtech.api.recipe.lookup.GTItemStackLookupIngredient;
import gregtech.api.recipe.lookup.GTOreDictLookupIngredient;
import gregtech.api.recipe.lookup.GTRecipeLookupIngredient;

import java.util.ArrayList;
import java.util.List;

/**
 * Private to one lookupCandidateStream call. GT appends first occurrences
 * to this list and creates its own ordered, unique list for traversal.
 * Retain the positions only when both sequences have identical references.
 */
public final class IngredientOrder extends ArrayList<GTRecipeLookupIngredient> {
    private static final int MIN = 24;
    private static final int MAX = 16384;
    private transient char[] positions;
    private transient boolean disabled;

    public interface Branch {
        int gtnut$locate(View view, int from);
    }

    public interface Frame {
        void gtnut$seek(View view);
    }

    public static final class View {
        private final List<GTRecipeLookupIngredient> values;
        private final char[] table;

        private View(List<GTRecipeLookupIngredient> values, char[] table) {
            this.values = values;
            this.table = table;
        }

        public int next(GTRecipeLookupIngredient a, GTRecipeLookupIngredient b, int from) {
            int end = values.size();
            if (from + 3 >= end) return from;
            int x = a == null ? -1 : find(values, table, a);
            if (x == from) return from;
            int y = b == null ? -1 : find(values, table, b);
            int next = Math.min(x < from ? end : x, y < from ? end : y);
            Meter sample = Meter.current(Meter.ORDER);
            if (sample != null && sample != Meter.ORIGINAL && next > from) sample.saved(next - from);
            return next;
        }
    }

    private static boolean builtIn(Object value) {
        if (value == null) return false;
        Class<?> type = value.getClass();
        return type == GTItemStackLookupIngredient.class || type == GTItemDataLookupIngredient.class
                || type == GTOreDictLookupIngredient.class || type == GTFluidLookupIngredient.class;
    }

    private static int slot(Object key, int mask) {
        int hash = key.hashCode() * 0x9e3779b9;
        return (hash ^ (hash >>> 16)) & mask;
    }

    private static int find(List<GTRecipeLookupIngredient> list, char[] table, Object key) {
        int mask = table.length - 1;
        int i = slot(key, mask);
        while (table[i] != 0) {
            int position = table[i] - 1;
            if (list.get(position).equals(key)) return position;
            i = (i + 1) & mask;
        }
        return -1;
    }

    private void insert(int position) {
        int mask = positions.length - 1;
        int i = slot(get(position), mask);
        while (positions[i] != 0) i = (i + 1) & mask;
        positions[i] = (char) (position + 1);
    }

    @Override public boolean contains(Object value) {
        Meter sample = Meter.current(Meter.ORDER);
        if (sample == Meter.ORIGINAL) sample = null;
        if (sample != null) sample.attempt();
        if (positions == null || !builtIn(value)) return super.contains(value);
        long start = sample == null ? 0 : sample.hit(Meter.ORDER);
        boolean present = find(this, positions, value) >= 0;
        if (start != 0) sample.finish(start);
        return present;
    }

    @Override public boolean add(GTRecipeLookupIngredient value) {
        boolean added = super.add(value);
        int n = size();
        if (disabled) return added;
        if (n > MAX || !builtIn(value)) {
            disabled = true;
            positions = null;
        } else if (n == MIN || positions != null && n * 2 > positions.length) {
            positions = new char[n == MIN ? 64 : positions.length << 1];
            for (int i = 0; i < n; ++i) insert(i);
        } else if (positions != null) insert(n - 1);
        return added;
    }

    public View handOff(List<GTRecipeLookupIngredient> ordered) {
        if (positions == null || ordered.size() != size()) return null;
        for (int i = 0; i < size(); ++i) if (ordered.get(i) != get(i)) return null;
        View result = new View(ordered, positions);
        disabled = true;
        positions = null;
        return result;
    }
}
