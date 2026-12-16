package com.monindo.protocol.modbus;

/**
 * A unit identifier (TCP) or a slave address (serial line).
 *
 * @param value 0 to 255; on a serial line 0 is broadcast and 248 to 255 are reserved
 */
public record UnitId(int value) {

    /** The serial broadcast address. */
    public static final UnitId BROADCAST = new UnitId(0);
    /** The unit id for a device that is directly on TCP. */
    public static final UnitId TCP_DIRECT = new UnitId(0xFF);

    /**
     * Validates the value.
     *
     * @param value 0 to 255
     */
    public UnitId {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("unit id out of range 0-255: " + value);
        }
    }

    /**
     * Tells if the value is the address of one slave on a serial line.
     *
     * @return {@code true} for 1 to 247
     */
    public boolean isSerialSlave() {
        return value >= 1 && value <= 247;
    }
}
