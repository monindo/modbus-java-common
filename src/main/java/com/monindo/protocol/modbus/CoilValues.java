package com.monindo.protocol.modbus;

import java.util.Arrays;

/**
 * An immutable sequence of bits: the states of coils or of discrete inputs. Index 0 is the first item of the request,
 * not address 0.
 *
 * {@snippet :
 * CoilValues valves = CoilValues.of(true, false, true);   // 3 coils
 * boolean second = valves.get(1);                         // false
 * }
 *
 * <p>Two sequences are equal if they hold the same states in the same order.
 */
public final class CoilValues {

    private final boolean[] values;

    private CoilValues(boolean[] values) {
        this.values = values;
    }

    /**
     * Creates a sequence from states.
     *
     * @param source the states, {@code true} for on; the method copies the array
     * @return the sequence, which can be empty
     */
    public static CoilValues of(boolean... source) {
        return new CoilValues(source.clone());
    }

    /**
     * Gives the number of states.
     *
     * @return the size, 0 or more
     */
    public int size() {
        return values.length;
    }

    /**
     * Gives one state.
     *
     * @param index the position in this sequence, 0 to {@code size() - 1}
     * @return {@code true} for on
     * @throws IndexOutOfBoundsException if the index is not in this sequence
     */
    public boolean get(int index) {
        return values[index];
    }

    /**
     * Gives a copy of the states. A change to the copy does not change this sequence.
     *
     * @return a new array
     */
    public boolean[] toArray() {
        return values.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CoilValues c && Arrays.equals(values, c.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return "CoilValues" + Arrays.toString(values);
    }
}
