package com.monindo.protocol.modbus;

import java.util.Arrays;
import java.util.HexFormat;

/**
 * An immutable sequence of bytes: the data of a diagnostics function, of a device identification object or of a
 * device-specific function. It copies the array that it gets and the array that it gives.
 *
 * {@snippet :
 * DataBytes echo = DataBytes.of((byte) 0xA5, (byte) 0x37);
 * int first = echo.get(0);                                // 165: bytes read as unsigned
 * }
 *
 * <p>Two sequences are equal if they hold the same bytes in the same order. {@link #toString()} shows the bytes in
 * hexadecimal.
 */
public final class DataBytes {

    private final byte[] bytes;

    private DataBytes(byte[] bytes) {
        this.bytes = bytes;
    }

    /**
     * Creates a sequence from bytes.
     *
     * @param source the bytes; the method copies the array
     * @return the sequence, which can be empty
     */
    public static DataBytes of(byte... source) {
        return new DataBytes(source.clone());
    }

    /**
     * Creates a sequence from a part of an array.
     *
     * @param source the array; the method copies the part
     * @param from   the first index, included
     * @param to     the last index, excluded
     * @return the sequence of {@code to - from} bytes
     * @throws IllegalArgumentException if {@code from} is negative, if {@code to} is more than the length of the
     *                                  array, or if {@code from} is more than {@code to}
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
     * @return the length, 0 or more
     */
    public int length() {
        return bytes.length;
    }

    /**
     * Gives one byte, read as unsigned.
     *
     * @param index the position, 0 to {@code length() - 1}
     * @return the byte, 0 to 255
     * @throws IndexOutOfBoundsException if the index is not in this sequence
     */
    public int get(int index) {
        return bytes[index] & 0xFF;
    }

    /**
     * Gives a copy of the bytes. A change to the copy does not change this sequence.
     *
     * @return a new array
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
