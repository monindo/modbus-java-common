package com.monindo.protocol.modbus;

/** Base class of the failures that the library reports. */
public abstract class ModbusException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    protected ModbusException(String message) {
        super(message);
    }
}
