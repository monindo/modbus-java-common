package com.monindo.protocol.modbus;

/**
 * A bound of the library was reached, so the library did not accept the request. Nothing was sent:
 * {@link #delivery()} is {@link Delivery#NOT_SENT}.
 *
 * <p>Send the request again later, or raise the bound on the builder. The message names the bound.
 */
public final class ModbusOverloadException extends ModbusException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the failure.
     *
     * @param message the description, without secrets or raw peer data
     */
    public ModbusOverloadException(String message) {
        super(message, Delivery.NOT_SENT, null);
    }
}
