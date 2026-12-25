package com.monindo.protocol.modbus;

/**
 * The answer does not agree with the request: for example an answer from another unit, more registers than
 * requested, or a write confirmation with another address or value. The library does not use such an answer.
 *
 * <p>Some devices have a known fault of this kind. If a tolerance of the builder accepts the fault, {@link #tolerance()}
 * and the message name the tolerance to add.
 */
public final class ModbusProtocolException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusProtocolException(String message) {
        super(message);
    }

    /**
     * Creates the failure of a request.
     *
     * @param message   the description, without secrets or raw peer data
     * @param delivery  if the request can have reached the device
     * @param tolerance the name of the tolerance of the builder that accepts this fault, or {@code null} for none
     */
    public ModbusProtocolException(String message, Delivery delivery, String tolerance) {
        super(message, delivery, tolerance);
    }
}
