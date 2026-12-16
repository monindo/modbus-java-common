package com.monindo.protocol.modbus;

import java.util.Map;

/**
 * An exception code. An unknown code keeps its number.
 *
 * @param value 0 to 255
 */
public record ExceptionCode(int value) {

    /** Illegal function (01). */
    public static final ExceptionCode ILLEGAL_FUNCTION = new ExceptionCode(1);
    /** Illegal data address (02). */
    public static final ExceptionCode ILLEGAL_DATA_ADDRESS = new ExceptionCode(2);
    /** Illegal data value (03). */
    public static final ExceptionCode ILLEGAL_DATA_VALUE = new ExceptionCode(3);
    /** Server device failure (04). */
    public static final ExceptionCode SERVER_DEVICE_FAILURE = new ExceptionCode(4);
    /** Acknowledge (05). */
    public static final ExceptionCode ACKNOWLEDGE = new ExceptionCode(5);
    /** Server device busy (06). */
    public static final ExceptionCode SERVER_DEVICE_BUSY = new ExceptionCode(6);
    /** Memory parity error (08). */
    public static final ExceptionCode MEMORY_PARITY_ERROR = new ExceptionCode(8);
    /** Gateway path unavailable (0A). */
    public static final ExceptionCode GATEWAY_PATH_UNAVAILABLE = new ExceptionCode(10);
    /** Gateway target device failed to respond (0B). */
    public static final ExceptionCode GATEWAY_TARGET_DEVICE_FAILED_TO_RESPOND = new ExceptionCode(11);

    private static final Map<Integer, String> NAMES = Map.of(
            1, "IllegalFunction", 2, "IllegalDataAddress", 3, "IllegalDataValue", 4, "ServerDeviceFailure",
            5, "Acknowledge", 6, "ServerDeviceBusy", 8, "MemoryParityError", 10, "GatewayPathUnavailable",
            11, "GatewayTargetDeviceFailedToRespond");

    /**
     * Validates the value.
     *
     * @param value 0 to 255
     */
    public ExceptionCode {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("exception code out of range 0-255: " + value);
        }
    }

    /**
     * Gives the name of the code.
     *
     * @return the name, or {@code Unknown}
     */
    public String name() {
        return NAMES.getOrDefault(value, "Unknown");
    }

    /**
     * Tells if the standard defines the code.
     *
     * @return {@code true} for a defined code
     */
    public boolean isDefined() {
        return NAMES.containsKey(value);
    }
}
