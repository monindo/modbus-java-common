package com.monindo.protocol.modbus;

/**
 * The unit identifier of a Modbus TCP request, or the slave address of a request on a serial line.
 *
 * <p>On a serial line, the address selects one device. Addresses 1 to 247 select one slave. Address 0 is the
 * {@linkplain #BROADCAST broadcast} address: every slave does the request and no slave answers, so a broadcast is
 * only for writes. Addresses 248 to 255 are reserved. Section 2.2 of the serial line specification gives these rules.
 *
 * <p>On Modbus TCP, the IP address selects the device. A gateway uses the unit identifier to select a device behind
 * it. For a device that is directly on TCP, the TCP implementation guide recommends {@link #TCP_DIRECT} (255). Some
 * devices expect another value: read the manual of the device.
 *
 * @param value 0 to 255
 * @spec https://www.modbus.org/file/secure/modbusoverserial.pdf
 *       MODBUS over Serial Line Specification and Implementation Guide V1.02
 * @spec https://www.modbus.org/file/secure/messagingimplementationguide.pdf
 *       MODBUS Messaging on TCP/IP Implementation Guide V1.0b
 */
public record UnitId(int value) {

    /** The broadcast address of a serial line, 0. Only a write can be a broadcast. */
    public static final UnitId BROADCAST = new UnitId(0);
    /** The unit identifier for a device that is directly on TCP, 255. */
    public static final UnitId TCP_DIRECT = new UnitId(0xFF);

    /**
     * Creates a unit identifier.
     *
     * @param value 0 to 255
     * @throws IllegalArgumentException if the value is out of range
     */
    public UnitId {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("unit id out of range 0-255: " + value);
        }
    }

    /**
     * Tells if the value is the address of one slave on a serial line.
     *
     * @return {@code true} for 1 to 247; {@code false} for the broadcast address 0 and the reserved addresses 248 to
     *         255
     */
    public boolean isSerialSlave() {
        return value >= 1 && value <= 247;
    }
}
