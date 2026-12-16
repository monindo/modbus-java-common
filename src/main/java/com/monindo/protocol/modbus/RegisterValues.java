package com.monindo.protocol.modbus;

import java.util.Arrays;

/** An immutable sequence of 16-bit registers, each 0 to 65535. */
public final class RegisterValues {

    private final int[] values;

    private RegisterValues(int[] values) {
        this.values = values;
    }

    /**
     * Copies registers.
     *
     * @param source the values, each 0 to 65535
     * @return the registers
     * @throws IllegalArgumentException if a value is out of range
     */
    public static RegisterValues of(int... source) {
        int[] copy = source.clone();
        for (int v : copy) {
            if (v < 0 || v > 0xFFFF) {
                throw new IllegalArgumentException("register out of range 0-65535: " + v);
            }
        }
        return new RegisterValues(copy);
    }

    /**
     * Gives the number of registers.
     *
     * @return the size
     */
    public int size() {
        return values.length;
    }

    /**
     * Gives one register.
     *
     * @param index the position
     * @return the value, 0 to 65535
     */
    public int get(int index) {
        return values[index];
    }

    /**
     * Gives a copy of the registers.
     *
     * @return the copy
     */
    public int[] toArray() {
        return values.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RegisterValues r && Arrays.equals(values, r.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return "RegisterValues" + Arrays.toString(values);
    }
}
