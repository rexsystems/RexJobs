package me.rexsystems.rexJobs.protection;

import java.util.Arrays;

/**
 * A compact set of ints kept sorted, so it can be saved as-is into a chunk's int array and searched quickly.
 * Not thread safe; callers lock.
 */
public final class SortedIntSet {

    private int[] values;
    private int size;

    public SortedIntSet() {
        this.values = new int[8];
    }

    public SortedIntSet(int[] initial) {
        int[] copy = initial == null ? new int[0] : initial.clone();
        Arrays.sort(copy);
        // Remove duplicates that a corrupted array could hold.
        int unique = 0;
        for (int i = 0; i < copy.length; i++) {
            if (i == 0 || copy[i] != copy[i - 1]) {
                copy[unique++] = copy[i];
            }
        }
        this.values = Arrays.copyOf(copy, Math.max(8, unique));
        this.size = unique;
    }

    public boolean contains(int value) {
        return Arrays.binarySearch(values, 0, size, value) >= 0;
    }

    public boolean add(int value) {
        int index = Arrays.binarySearch(values, 0, size, value);
        if (index >= 0) {
            return false;
        }
        int insert = -index - 1;
        if (size == values.length) {
            values = Arrays.copyOf(values, values.length * 2);
        }
        System.arraycopy(values, insert, values, insert + 1, size - insert);
        values[insert] = value;
        size++;
        return true;
    }

    public boolean remove(int value) {
        int index = Arrays.binarySearch(values, 0, size, value);
        if (index < 0) {
            return false;
        }
        System.arraycopy(values, index + 1, values, index, size - index - 1);
        size--;
        return true;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int[] toArray() {
        return Arrays.copyOf(values, size);
    }
}
