package com.monindo.protocol.modbus.codec;

import java.util.Objects;

/** The CRC of RTU frames: reflected polynomial 0xA001, start value 0xFFFF. The frame sends the low byte first. */
public final class Crc16 {

    private static final int[] TABLE = table();

    private Crc16() {
    }

    /**
     * Computes the CRC of a part of an array.
     *
     * @param data   the array
     * @param offset the first byte
     * @param length the number of bytes
     * @return the CRC, 0 to 65535
     */
    public static int compute(byte[] data, int offset, int length) {
        Objects.checkFromIndexSize(offset, length, data.length);
        int crc = 0xFFFF;
        for (int i = offset; i < offset + length; i++) {
            crc = crc >>> 8 ^ TABLE[(crc ^ data[i]) & 0xFF];
        }
        return crc;
    }

    private static int[] table() {
        int[] table = new int[256];
        for (int n = 0; n < table.length; n++) {
            int crc = n;
            for (int bit = 0; bit < 8; bit++) {
                crc = (crc & 1) != 0 ? crc >>> 1 ^ 0xA001 : crc >>> 1;
            }
            table[n] = crc;
        }
        return table;
    }
}
