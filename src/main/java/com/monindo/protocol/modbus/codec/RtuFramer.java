package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import com.monindo.protocol.modbus.UnitId;

/** RTU frames: address, PDU and CRC. {@link RtuDecoder} finds the frames in a stream. */
public final class RtuFramer {

    private RtuFramer() {
    }

    /**
     * Encodes a frame.
     *
     * @param address 0 to 247
     * @param pdu     1 to 253 bytes
     * @return the frame
     */
    public static byte[] encode(UnitId address, byte[] pdu) {
        SerialFrame.requireEncodable(address, pdu);
        byte[] frame = new byte[pdu.length + 3];
        frame[0] = (byte) address.value();
        System.arraycopy(pdu, 0, frame, 1, pdu.length);
        int crc = Crc16.compute(frame, 0, pdu.length + 1);
        frame[pdu.length + 1] = (byte) crc;
        frame[pdu.length + 2] = (byte) (crc >>> 8);
        return frame;
    }

    /**
     * Decodes one complete frame.
     *
     * @param frame the frame, without other bytes
     * @return the content
     * @throws DecodeException if the size or the CRC is wrong
     */
    public static SerialFrame decode(byte[] frame) {
        if (frame.length < Limits.RTU_ADU_MIN) {
            throw DecodeException.of(Reason.TRUNCATED, "RTU frame shorter than 4 bytes", frame);
        }
        if (frame.length > Limits.RTU_ADU_MAX) {
            throw DecodeException.of(Reason.TOO_LONG, "RTU frame longer than 256 bytes", frame);
        }
        if (!crcMatches(frame, 0, frame.length)) {
            throw DecodeException.of(Reason.BAD_CHECKSUM, "CRC", frame);
        }
        return new SerialFrame(new UnitId(frame[0] & 0xFF), DataBytes.copyOfRange(frame, 1, frame.length - 2));
    }

    static boolean crcMatches(byte[] data, int offset, int length) {
        int crc = Crc16.compute(data, offset, length - 2);
        return (data[offset + length - 2] & 0xFF) == (crc & 0xFF)
                && (data[offset + length - 1] & 0xFF) == crc >>> 8;
    }
}
