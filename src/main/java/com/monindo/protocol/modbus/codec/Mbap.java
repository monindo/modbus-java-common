package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.DecodeException;
import com.monindo.protocol.modbus.DecodeException.Reason;
import com.monindo.protocol.modbus.UnitId;
import java.util.Objects;

/** The Modbus TCP header: transaction id, protocol id, length and unit id. */
public final class Mbap {

    /** The protocol id of Modbus. */
    public static final int PROTOCOL_ID = 0;

    private Mbap() {
    }

    /**
     * A decoded header. The receiver decides what to do with another protocol id than 0.
     *
     * @param transactionId 0 to 65535
     * @param protocolId    0 to 65535
     * @param length        the bytes that follow the length field, unit id included, 2 to 254
     * @param unitId        the unit id
     */
    public record Header(int transactionId, int protocolId, int length, UnitId unitId) {

        /**
         * Gives the number of bytes that follow the header.
         *
         * @return the PDU length, 1 to 253
         */
        public int pduLength() {
            return length - 1;
        }
    }

    /**
     * A decoded unit.
     *
     * @param header the header
     * @param pdu    the PDU
     */
    public record Frame(Header header, DataBytes pdu) {
    }

    /**
     * Encodes a unit with protocol id 0.
     *
     * @param transactionId 0 to 65535
     * @param unitId        the unit id
     * @param pdu           1 to 253 bytes
     * @return the unit
     */
    public static byte[] encode(int transactionId, UnitId unitId, byte[] pdu) {
        Objects.requireNonNull(unitId, "unitId");
        if (transactionId < 0 || transactionId > 0xFFFF || pdu.length < 1 || pdu.length > Limits.PDU_MAX) {
            throw new IllegalArgumentException("transaction id or PDU length out of range");
        }
        byte[] adu = new byte[Limits.MBAP_HEADER + pdu.length];
        adu[0] = (byte) (transactionId >>> 8);
        adu[1] = (byte) transactionId;
        adu[4] = (byte) (pdu.length + 1 >>> 8);
        adu[5] = (byte) (pdu.length + 1);
        adu[6] = (byte) unitId.value();
        System.arraycopy(pdu, 0, adu, Limits.MBAP_HEADER, pdu.length);
        return adu;
    }

    /**
     * Decodes the first {@value Limits#MBAP_HEADER} bytes. A stream reader calls it before it reads the PDU.
     *
     * @param data at least 7 bytes; bytes after the header are not read
     * @return the header
     * @throws DecodeException if bytes are missing or the length is impossible
     */
    public static Header decodeHeader(byte[] data) {
        if (data.length < Limits.MBAP_HEADER) {
            throw DecodeException.of(Reason.TRUNCATED, "header needs 7 bytes", data);
        }
        int length = u16(data, 4);
        if (length < 2 || length > Limits.PDU_MAX + 1) {
            throw DecodeException.of(Reason.LENGTH_MISMATCH, "length field outside 2-254", data);
        }
        return new Header(u16(data, 0), u16(data, 2), length, new UnitId(data[6] & 0xFF));
    }

    /**
     * Decodes one complete unit.
     *
     * @param adu the unit, without other bytes
     * @return the header and the PDU
     * @throws DecodeException if the length field does not agree with the array
     */
    public static Frame decode(byte[] adu) {
        if (adu.length > Limits.TCP_ADU_MAX) {
            throw DecodeException.of(Reason.TOO_LONG, "unit longer than 260 bytes", adu);
        }
        Header header = decodeHeader(adu);
        if (Limits.MBAP_HEADER + header.pduLength() != adu.length) {
            throw DecodeException.of(Reason.LENGTH_MISMATCH, "length field does not agree with the unit", adu);
        }
        return new Frame(header, DataBytes.copyOfRange(adu, Limits.MBAP_HEADER, adu.length));
    }

    private static int u16(byte[] data, int at) {
        return (data[at] & 0xFF) << 8 | data[at + 1] & 0xFF;
    }
}
