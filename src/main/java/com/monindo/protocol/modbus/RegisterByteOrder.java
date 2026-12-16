package com.monindo.protocol.modbus;

/** The order of the two bytes inside a register, as the device stores it. */
public enum RegisterByteOrder {
    /** As the standard says: the most significant byte first. */
    BIG_ENDIAN,
    /** The device swaps the two bytes. */
    SWAPPED
}
