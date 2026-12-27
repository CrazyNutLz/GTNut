package io.github.crazynutlz.gtnut;

import gnu.trove.list.array.TIntArrayList;

/** Local builder for the monotonically increasing valid slots of a machine. */
public final class SlotBuffer extends TIntArrayList {
    private static final long serialVersionUID = 1L;
    private static final int[] EMPTY = new int[0];
    private long slots;

    public SlotBuffer() {
        super(EMPTY, 0, true);
    }

    @Override public boolean add(int value) {
        // A caller inserting out of order, a duplicate or a negative value also
        // switches permanently to the original list rather than losing data.
        if (_data == EMPTY && (value & ~63) == 0 && (slots >>> value) == 0) {
            slots |= 1L << value;
        } else {
            if (_data == EMPTY) {
                _pos = Long.bitCount(slots);
                _data = new int[Math.max(16, _pos * 2)];
                emit(_data, slots);
            }
            super.add(value);
        }
        return true;
    }

    private static void emit(int[] dest, long bits) {
        int pos = 0;
        if ((bits & (bits + 1)) == 0) {
            for (int i = 0, size = Long.bitCount(bits); i < size; i++) dest[i] = i;
            return;
        }
        while (bits != 0) {
            dest[pos++] = Long.numberOfTrailingZeros(bits);
            bits &= bits - 1;
        }
    }

    @Override public int[] toArray() {
        if (_data != EMPTY) return super.toArray();
        int[] result = new int[Long.bitCount(slots)];
        emit(result, slots);
        return result;
    }
}
