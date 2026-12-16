package com.monindo.protocol.modbus.serial;

/** The parity of a serial line. */
public enum Parity {
    /** Even, the default of the standard. */
    EVEN,
    /** Odd. */
    ODD,
    /** No parity bit; the standard then uses two stop bits. */
    NONE
}
