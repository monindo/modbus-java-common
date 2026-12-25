package com.monindo.protocol.modbus;

/**
 * The connection or the line could not be used: it could not be opened, it was lost, or the client or the server is
 * closed.
 *
 * <p>A request that fails with this exception after it was sent can have reached the device: a write can have been
 * done. {@link #delivery()} tells if the request was sent.
 */
public final class ModbusConnectionException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusConnectionException(String message) {
        super(message);
    }

    /**
     * Creates the failure of a request.
     *
     * @param message  the description, without secrets or raw peer data
     * @param delivery if the request can have reached the device
     */
    public ModbusConnectionException(String message, Delivery delivery) {
        super(message, delivery, null);
    }
}
