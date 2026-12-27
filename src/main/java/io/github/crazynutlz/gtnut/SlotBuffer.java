package io.github.crazynutlz.gtnut;

import gnu.trove.list.array.TIntArrayList;

/**
 * Private to GT's append / toArray sequence. The original caller never passes
 * this builder to a mod. Every returned array is still a fresh, mutable result.
 */
public final class SlotBuffer extends TIntArrayList {
    private static final long serialVersionUID = 1L;
    private static final int[] EMPTY = new int[0];
    private int first, second, third, fourth;

    public SlotBuffer() {
        super(EMPTY, 0, true);
    }

    @Override public boolean add(int value) {
        switch (_pos) {
            case 0: first = value; break;
            case 1: second = value; break;
            case 2: third = value; break;
            case 3: fourth = value; break;
            case 4:
                _data = new int[10];
                copyPrefix(_data);
                // fall through
            default: return super.add(value);
        }
        ++_pos;
        return true;
    }

    private void copyPrefix(int[] dest) {
        if (_pos > 0) dest[0] = first;
        if (_pos > 1) dest[1] = second;
        if (_pos > 2) dest[2] = third;
        if (_pos > 3) dest[3] = fourth;
    }

    @Override public int[] toArray() {
        if (_pos > 4) return super.toArray();
        int[] result = new int[_pos];
        copyPrefix(result);
        return result;
    }
}
