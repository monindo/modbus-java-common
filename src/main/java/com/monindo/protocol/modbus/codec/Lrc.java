package com.monindo.protocol.modbus.codec;

import java.util.Objects;

/** The check byte of ASCII frames: the two's complement of the 8-bit sum of the bytes before hexadecimal encoding. */
public final class Lrc {

    private Lrc() {
    }

    /**
     * Computes the LRC of a part of an array.
     *
     * @param data   the array
     * @param offset the first byte
     * @param length the number of bytes
     * @return the LRC, 0 to 255
     */
    public static int compute(byte[] data, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, data.length);
        int sum = 0;
        for (int i = offset; i < offset + length; i++) {
            sum += data[i];
        }
        return -sum & 0xFF;
    }
}
