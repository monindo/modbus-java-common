package com.monindo.protocol.modbus;

/** A configured bound is reached, so the request was not accepted. */
public final class ModbusOverloadException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusOverloadException(String message) {
        super(message);
    }
}
