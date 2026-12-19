package com.monindo.protocol.modbus;

/**
 * No answer arrived within the time limit of the request.
 *
 * <p>The request can have reached the device: a write can have been done. Read the value to know. The client never
 * sends a write again by itself.
 */
public final class ModbusTimeoutException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusTimeoutException(String message) {
        super(message);
    }
}
