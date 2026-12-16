package com.monindo.protocol.modbus;

import java.util.Arrays;
import java.util.HexFormat;

/** An immutable sequence of bytes. It copies the array that it gets and the array that it gives. */
public final class DataBytes {

    private final byte[] bytes;

    private DataBytes(byte[] bytes) {
        this.bytes = bytes;
    }

    /**
     * Copies bytes.
     *
     * @param source the bytes
     * @return the value
     */
    public static DataBytes of(byte... source) {
        return new DataBytes(source.clone());
    }

    /**
     * Copies a part of an array.
     *
     * @param source the array
     * @param from   the first index
     * @param to     the index after the last one
     * @return the value
     */
    public static DataBytes copyOfRange(byte[] source, int from, int to) {
        if (from < 0 || to > source.length || from > to) {
            throw new IllegalArgumentException("range " + from + ".." + to + " outside " + source.length + " bytes");
        }
        return new DataBytes(Arrays.copyOfRange(source, from, to));
    }

    /**
     * Gives the number of bytes.
     *
     * @return the length
     */
    public int length() {
        return bytes.length;
    }

    /**
     * Gives one byte.
     *
     * @param index the position
     * @return the byte, 0 to 255
     */
    public int get(int index) {
        return bytes[index] & 0xFF;
    }

    /**
     * Gives a copy of the bytes.
     *
     * @return the copy
     */
    public byte[] toByteArray() {
        return bytes.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof DataBytes d && Arrays.equals(bytes, d.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "DataBytes[" + bytes.length + ": " + HexFormat.of().formatHex(bytes) + "]";
    }
}
