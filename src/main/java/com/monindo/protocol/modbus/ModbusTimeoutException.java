package com.monindo.protocol.modbus;

/** No answer arrived in the time limit. A write can still have been done. */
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
