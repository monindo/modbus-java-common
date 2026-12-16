package com.monindo.protocol.modbus;

import java.util.Arrays;

/** An immutable sequence of coils or discrete inputs. */
public final class CoilValues {

    private final boolean[] values;

    private CoilValues(boolean[] values) {
        this.values = values;
    }

    /**
     * Copies coils.
     *
     * @param source the states
     * @return the coils
     */
    public static CoilValues of(boolean... source) {
        return new CoilValues(source.clone());
    }

    /**
     * Gives the number of coils.
     *
     * @return the size
     */
    public int size() {
        return values.length;
    }

    /**
     * Gives one coil.
     *
     * @param index the position
     * @return the state
     */
    public boolean get(int index) {
        return values[index];
    }

    /**
     * Gives a copy of the coils.
     *
     * @return the copy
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
