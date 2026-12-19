package com.monindo.protocol.modbus.serial;

/**
 * The framing on a serial line: how a frame starts and ends, and how it is checked. Every device supports RTU; ASCII
 * is optional. All devices on one line use the same mode.
 *
 * @spec https://www.modbus.org/file/secure/modbusoverserial.pdf
 *       MODBUS over Serial Line Specification and Implementation Guide V1.02
 */
public enum SerialMode {
    /** Binary frames that silences of 3.5 characters separate, with a CRC-16 check (section 2.5.1). */
    RTU,
    /** Text frames of hexadecimal characters, from a colon to CR LF, with an LRC check (section 2.5.2). */
    ASCII
}
