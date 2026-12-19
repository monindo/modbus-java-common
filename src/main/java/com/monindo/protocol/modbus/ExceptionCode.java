package com.monindo.protocol.modbus;

import java.util.Map;

/**
 * The code of an exception response: why a server did not do a request. Section 7 of the application protocol
 * specification defines the codes that have a constant here.
 *
 * <p>A code that the specification does not define is still a valid value: it keeps its number, and
 * {@link #isDefined()} gives {@code false}. Two codes are equal if they have the same number, so compare a code with
 * {@link #equals(Object)}, not with {@code ==}.
 *
 * {@snippet :
 * if (failure instanceof ModbusExceptionResponse refused
 *         && refused.exceptionCode().equals(ExceptionCode.ILLEGAL_DATA_ADDRESS)) {
 *     // the device has no item at this address
 * }
 * }
 *
 * @param value 0 to 255
 * @spec https://www.modbus.org/file/secure/modbusprotocolspecification.pdf
 *       MODBUS Application Protocol Specification V1.1b3
 */
public record ExceptionCode(int value) {

    /** Illegal function (01): the server does not accept the function code, or does not accept it now. */
    public static final ExceptionCode ILLEGAL_FUNCTION = new ExceptionCode(1);
    /** Illegal data address (02): an address of the request, or its range of items, is not valid. */
    public static final ExceptionCode ILLEGAL_DATA_ADDRESS = new ExceptionCode(2);
    /** Illegal data value (03): a value of the request is not permitted, for example a length. */
    public static final ExceptionCode ILLEGAL_DATA_VALUE = new ExceptionCode(3);
    /** Server device failure (04): the server failed while it did the request. */
    public static final ExceptionCode SERVER_DEVICE_FAILURE = new ExceptionCode(4);
    /** Acknowledge (05): the server accepted a long request and works on it. Ask later for the result. */
    public static final ExceptionCode ACKNOWLEDGE = new ExceptionCode(5);
    /** Server device busy (06): the server works on a long request. Send the request again later. */
    public static final ExceptionCode SERVER_DEVICE_BUSY = new ExceptionCode(6);
    /** Memory parity error (08): a file of the server failed a consistency check (functions 20 and 21). */
    public static final ExceptionCode MEMORY_PARITY_ERROR = new ExceptionCode(8);
    /** Gateway path unavailable (0A): the gateway has no path to the target device. */
    public static final ExceptionCode GATEWAY_PATH_UNAVAILABLE = new ExceptionCode(10);
    /** Gateway target device failed to respond (0B): the gateway got no answer from the target device. */
    public static final ExceptionCode GATEWAY_TARGET_DEVICE_FAILED_TO_RESPOND = new ExceptionCode(11);

    private static final Map<Integer, String> NAMES = Map.of(
            1, "IllegalFunction", 2, "IllegalDataAddress", 3, "IllegalDataValue", 4, "ServerDeviceFailure",
            5, "Acknowledge", 6, "ServerDeviceBusy", 8, "MemoryParityError", 10, "GatewayPathUnavailable",
            11, "GatewayTargetDeviceFailedToRespond");

    /**
     * Creates an exception code.
     *
     * @param value 0 to 255
     * @throws IllegalArgumentException if the value is out of range
     */
    public ExceptionCode {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("exception code out of range 0-255: " + value);
        }
    }

    /**
     * Gives the name of the code, in one word, for example {@code IllegalDataAddress}.
     *
     * @return the name, or {@code Unknown} for a code that the specification does not define
     */
    public String name() {
        return NAMES.getOrDefault(value, "Unknown");
    }

    /**
     * Tells if the specification defines the code.
     *
     * @return {@code true} for the codes that have a constant in this class
     */
    public boolean isDefined() {
        return NAMES.containsKey(value);
    }
}
