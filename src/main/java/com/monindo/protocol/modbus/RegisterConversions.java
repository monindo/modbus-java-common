package com.monindo.protocol.modbus;

import java.util.Objects;

/** Converts between registers and wider values. The caller always gives both orders. */
public final class RegisterConversions {

    private RegisterConversions() {
    }

    /**
     * Reads a 32-bit value from two registers.
     *
     * @param registers the registers
     * @param index     the first register
     * @param words     the register order
     * @param bytes     the byte order inside a register
     * @return the value
     */
    public static int toInt32(RegisterValues registers, int index, WordOrder words, RegisterByteOrder bytes) {
        return (int) read(registers, index, 2, words, bytes);
    }

    /**
     * Reads a 64-bit value from four registers.
     *
     * @param registers the registers
     * @param index     the first register
     * @param words     the register order
     * @param bytes     the byte order inside a register
     * @return the value
     */
    public static long toInt64(RegisterValues registers, int index, WordOrder words, RegisterByteOrder bytes) {
        return read(registers, index, 4, words, bytes);
    }

    /**
     * Writes a 32-bit value into two registers.
     *
     * @param value the value
     * @param words the register order
     * @param bytes the byte order inside a register
     * @return the registers
     */
    public static RegisterValues fromInt32(int value, WordOrder words, RegisterByteOrder bytes) {
        return write(value, 2, words, bytes);
    }

    /**
     * Writes a 64-bit value into four registers.
     *
     * @param value the value
     * @param words the register order
     * @param bytes the byte order inside a register
     * @return the registers
     */
    public static RegisterValues fromInt64(long value, WordOrder words, RegisterByteOrder bytes) {
        return write(value, 4, words, bytes);
    }

    private static long read(RegisterValues registers, int index, int count, WordOrder words,
            RegisterByteOrder bytes) {
        Objects.requireNonNull(words, "words");
        Objects.requireNonNull(bytes, "bytes");
        Objects.checkFromIndexSize(index, count, registers.size());
        long result = 0;
        for (int i = 0; i < count; i++) {
            int at = words == WordOrder.HIGH_WORD_FIRST ? i : count - 1 - i;
            result = result << 16 | order(registers.get(index + at), bytes);
        }
        return result;
    }

    private static RegisterValues write(long value, int count, WordOrder words, RegisterByteOrder bytes) {
        Objects.requireNonNull(words, "words");
        Objects.requireNonNull(bytes, "bytes");
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            int at = words == WordOrder.HIGH_WORD_FIRST ? i : count - 1 - i;
            out[at] = order((int) (value >>> 16 * (count - 1 - i)) & 0xFFFF, bytes);
        }
        return RegisterValues.of(out);
    }

    private static int order(int register, RegisterByteOrder bytes) {
        return bytes == RegisterByteOrder.BIG_ENDIAN ? register : (register & 0xFF) << 8 | register >>> 8;
    }
}
