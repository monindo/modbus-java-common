package com.monindo.protocol.modbus;

/** The order of the registers of a value that is wider than one register. Devices differ, so there is no default. */
public enum WordOrder {
    /** The most significant register has the lowest address. */
    HIGH_WORD_FIRST,
    /** The least significant register has the lowest address. */
    LOW_WORD_FIRST
}
