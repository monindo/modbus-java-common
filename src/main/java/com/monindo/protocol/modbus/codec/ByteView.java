package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;

/**
 * A read cursor inside a part of an array. Every read checks the remaining length before it reads or allocates.
 */
final class ByteView {

    private final byte[] data;
    private final int end;
    private int position;

    ByteView(byte[] data) {
        this.data = data;
        this.end = data.length;
    }

    int remaining() {
        return end - position;
    }

    /** Fails unless {@code count} bytes remain. */
    void require(int count) {
        if (count < 0 || count > remaining()) {
            throw DecodeException.forRequest(DecodeException.Reason.TRUNCATED, 3, "input ends early", data);
        }
    }

    int u8() {
        require(1);
        return data[position++] & 0xFF;
    }

    int u16() {
        require(2);
        int value = (data[position] & 0xFF) << 8 | data[position + 1] & 0xFF;
        position += 2;
        return value;
    }

    DataBytes bytes(int count) {
        require(count);
        DataBytes value = DataBytes.copyOfRange(data, position, position + count);
        position += count;
        return value;
    }

    int[] registers(int count) {
        require(Math.multiplyExact(count, 2));
        int[] values = new int[count];
        for (int i = 0; i < count; i++) {
            values[i] = u16();
        }
        return values;
    }

    boolean[] bits(int byteCount, int quantity) {
        require(byteCount);
        boolean[] values = new boolean[quantity];
        for (int i = 0; i < quantity; i++) {
            values[i] = (data[position + i / 8] >>> i % 8 & 1) != 0;
        }
        position += byteCount;
        return values;
    }

    /** Fails if bytes remain. */
    void end() {
        if (remaining() != 0) {
            throw DecodeException.forRequest(DecodeException.Reason.TRAILING_BYTES, 3, "bytes after the end", data);
        }
    }
}
