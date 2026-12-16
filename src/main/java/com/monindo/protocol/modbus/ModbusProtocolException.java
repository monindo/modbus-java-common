package com.monindo.protocol.modbus;

/** The answer does not agree with the request. */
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
}
