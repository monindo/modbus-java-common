package com.monindo.protocol.modbus;

/**
 * The connection or the line could not be used: it could not be opened, it was lost, or the client or the server is
 * closed.
 *
 * <p>A request that fails with this exception after it was sent can have reached the device: a write can have been
 * done. Read the value to know.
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
}
