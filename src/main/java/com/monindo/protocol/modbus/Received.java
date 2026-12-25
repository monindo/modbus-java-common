package com.monindo.protocol.modbus;

/**
 * Something that arrived while a request waited for its answer, and that was not this answer.
 * {@link ModbusTimeoutException#received()} gives what arrived during the wait. It tells a wiring fault or a wrong line
 * setting from a device that is off.
 */
public enum Received {
    /** Bytes that form no complete frame: noise, a frame that is cut, or a wrong speed or parity. */
    INVALID_BYTES,
    /** A frame whose CRC or LRC is wrong. */
    WRONG_CHECK,
    /** A valid frame from another unit. */
    OTHER_UNIT,
    /** A Modbus TCP answer whose protocol id is not 0. */
    WRONG_PROTOCOL_ID
}
