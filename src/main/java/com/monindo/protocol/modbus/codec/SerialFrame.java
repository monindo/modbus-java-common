package com.monindo.protocol.modbus.codec;

import com.monindo.protocol.modbus.DataBytes;
import com.monindo.protocol.modbus.UnitId;
import java.util.Objects;

/**
 * The content of a serial line frame.
 *
 * @param address the slave address; 0 is broadcast
 * @param pdu     the PDU
 */
public record SerialFrame(UnitId address, DataBytes pdu) {

    /** Validates the content. */
    public SerialFrame {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(pdu, "pdu");
    }

    static void requireEncodable(UnitId address, byte[] pdu) {
        if (address.value() > Limits.SERIAL_ADDRESS_MAX) {
            throw new IllegalArgumentException("serial address 248-255 is reserved: " + address.value());
        }
        if (pdu.length < 1 || pdu.length > Limits.PDU_MAX) {
            throw new IllegalArgumentException("PDU length out of range 1-253: " + pdu.length);
        }
    }
}
