package io.github.crazynutlz.gtnut;

import gregtech.api.interfaces.item.ItemStackSizeCalculator;
import net.minecraft.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/** Scoped to one call and never visible to the inventory. The original
 * calculator and merge pass still handle all stack limits and item state. */
public final class CompactRange implements ItemStackSizeCalculator {
    private static final Class<?> ARRAY_VIEW = Arrays.asList(new Object[0]).getClass();
    private static final Class<?> SUB_VIEW = Arrays.asList(new Object[1]).subList(0, 1).getClass();
    private final ItemStackSizeCalculator original;
    private int next;

    private CompactRange(ItemStackSizeCalculator original) {
        this.original = original;
    }

    public static ItemStackSizeCalculator wrap(List<?> input, List<?> slice, int start, int end,
                                                ItemStackSizeCalculator original) {
        int size = end - start;
        if (size < 49 || input.getClass() != ARRAY_VIEW || slice.getClass() != SUB_VIEW
                || start < 0 || end > input.size() || slice.size() != size) return original;
        // A hint only. An empty or already full bus should not buy a
        // cursor. Look for a gap followed by stock, with bounded work.
        int mid = start + (size >>> 1);
        boolean later = input.get(end - 1) != null || input.get(end - 2) != null;
        boolean middle = input.get(mid) != null;
        if (!later && !middle) return original;
        if (middle && input.get(start) != null && input.get(start + 1) != null) return original;
        return new CompactRange(original);
    }

    @Override public int getSlotStackLimit(int index, ItemStack stack) {
        return original.getSlotStackLimit(index, stack);
    }

    // GT moved the previous occupied reference into the preceding hole,
    // then cleared its old slot. The already scanned gap is therefore
    // still empty. Only plain array reads can be skipped in this pass.
    public int seek(List<?> slice, int index) {
        int pos = Math.max(index, next);
        int end = slice.size();
        while (pos < end && slice.get(pos) == null) ++pos;
        next = pos + 1;
        return pos;
    }
}
