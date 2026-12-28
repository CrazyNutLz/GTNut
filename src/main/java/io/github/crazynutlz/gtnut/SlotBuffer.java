package io.github.crazynutlz.gtnut;

import gnu.trove.list.array.TIntArrayList;

/**
 * Per-query builder. The supported GT method only calls add(int) and toArray().
 * Do not pass this to arbitrary list consumers. The offline fixture checks
 * those call sites in both layers before comparing their output.
 */
public final class SlotBuffer extends TIntArrayList {
    private static final long serialVersionUID = 1L;
    private static final int[] EMPTY = new int[0];
    private long slots;
    private int next;
    private final int capacityHint;

    public SlotBuffer(int hint) {
        super(EMPTY, 0, true);
        capacityHint = Math.min(hint, 128);
        if (hint > 64) {
            _data = new int[10];
            next = 64;
        }
    }

    @Override public boolean add(int value) {
        // Duplicates, decreasing, negative and high indices switch to array
        // storage for the rest of this call. Preserve every occurrence.
        if (value < 64 && value >= next) {
            slots |= 1L << value;
            next = value + 1;
            return true;
        }
        return append(value);
    }

    private boolean append(int value) {
        if (_data == EMPTY) {
            next = 64;
            _pos = Long.bitCount(slots);
            _data = new int[Math.max(16, _pos * 2)];
            emit(_data, slots);
        }
        if (_pos == _data.length) super.ensureCapacity(Math.max(capacityHint, _pos + 1));
        _data[_pos++] = value;
        return true;
    }

    private static void emit(int[] dest, long bits) {
        int pos = 0;
        while (bits != 0) {
            dest[pos++] = Long.numberOfTrailingZeros(bits);
            bits &= bits - 1;
        }
    }

    @Override public int[] toArray() {
        Meter sample = Meter.current(Meter.SLOTS);
        if (sample == Meter.ORIGINAL) sample = null;
        if (sample != null) sample.attempt();
        if (_data != EMPTY) return super.toArray();
        long start = sample == null ? 0 : sample.hit(Meter.SLOTS);
        int[] result = new int[Long.bitCount(slots)];
        emit(result, slots);
        if (start != 0) sample.finish(start);
        return result;
    }
}
