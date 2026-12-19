package com.monindo.protocol.modbus.serial;

/** The parity of a serial line. All devices on one line use the same parity. */
public enum Parity {
    /** Even, the default of the standard. */
    EVEN,
    /** Odd. */
    ODD,
    /**
     * No parity bit. The specification then asks for two stop bits, which {@link SerialSettings#of(int, Parity)}
     * sets. Some devices use one stop bit instead: read the manual of the device.
     */
    NONE
}
