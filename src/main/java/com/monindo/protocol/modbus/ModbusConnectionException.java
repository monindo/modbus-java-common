package com.monindo.protocol.modbus;

/** The connection or the line could not be used, or the library object is closed. */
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
