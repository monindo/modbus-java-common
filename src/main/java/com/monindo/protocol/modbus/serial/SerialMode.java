package com.monindo.protocol.modbus.serial;

/** The framing on a serial line. Every device supports RTU; ASCII is optional. */
public enum SerialMode {
    /** Binary frames with a CRC. */
    RTU,
    /** Hexadecimal frames with an LRC. */
    ASCII
}
